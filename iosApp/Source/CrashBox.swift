import Foundation
import UIKit
import Darwin
import os

/* MetroPulse crash black box (Swift side) — v2.
 *
 * Captures four independent traces so ANY death leaves evidence:
 *   1. ObjC NSExceptions (uncatchable from Kotlin) → "mp_crash_objc"
 *   2. POSIX signal deaths (SIGSEGV/SIGABRT/SIGBUS/SIGILL/SIGTRAP/SIGFPE).
 *      Metal/Skia faults and C++ std::terminate leave NO NSException and NO
 *      Kotlin exception — they previously looked like "external kills".
 *      The handler is async-signal-safe: it only calls open()/write()/close()
 *      on memory pre-allocated at install(), then re-raises the default
 *      action so the system still writes its own .ips report → "mp_sig"
 *   3. A 1 Hz heartbeat: uptime + os_proc_available_memory (the jetsam
 *      headroom) → "mp_hb". A silent death can now be classified:
 *      low avail = memory kill; tiny uptime + normal avail = external kill
 *      (signature/profile enforcement) or an untraced native fault
 *   4. The lifecycle stage ("boot"/"compose"/"active"/"suspended") →
 *      "mp_stage", mirrored into a signal-safe buffer for the handler
 *
 * The Kotlin side (CrashBox.ios.kt) captures uncaught Kotlin exceptions and
 * assembles the forensic verdict from these keys at the next launch. */

enum CrashBox {
    static let kObjc = "mp_crash_objc"
    static let kStage = "mp_stage"
    static let kPrevStage = "mp_prev_stage"
    static let kHb = "mp_hb"
    static let kHbPrev = "mp_hb_prev"
    static let kSig = "mp_sig"
    static let kVer = "mp_ver"

    /* signal-handler scratch space — allocated ONCE at install(), never freed */
    static var sigPath: UnsafeMutablePointer<CChar>? = nil
    static var sigMsg: [UnsafeMutablePointer<CChar>?] = .init(repeating: nil, count: 32)
    static var sigMsgLen: [Int] = .init(repeating: 0, count: 32)
    static var stageBuf: UnsafeMutablePointer<CChar>? = nil
    static var stageLen: Int = 0
    static var stagePrefix: UnsafeMutablePointer<CChar>? = nil
    static var stagePrefixLen: Int = 0
    static let watchSignals: [Int32] = [SIGILL, SIGTRAP, SIGABRT, SIGBUS, SIGFPE, SIGSEGV]

    static func install() {
        let d = UserDefaults.standard
        // hand the previous run's stage to the app (forensic verdict input)
        if let prev = d.string(forKey: kStage) {
            d.set(prev, forKey: kPrevStage)
        } else {
            d.removeObject(forKey: kPrevStage)
        }
        // rotate the previous run's LAST heartbeat into the forensic slot
        // BEFORE startHeartbeat() can overwrite it — collect() reads kHbPrev,
        // so the verdict always describes the run that actually died
        if let hb = d.string(forKey: kHb) {
            d.set(hb, forKey: kHbPrev)
        } else {
            d.removeObject(forKey: kHbPrev)
        }
        d.set("boot", forKey: kStage)
        // stamp the build version so every forensic verdict names the exact
        // IPA the user tested
        let ver = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
        d.set(ver, forKey: kVer)
        d.synchronize()

        /* pre-allocate the signal-report path and one fixed message per signal
         * so the handler never allocates */
        let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
        if let caches = caches {
            let path = caches.appendingPathComponent("mp_signal.txt").path
            let p = UnsafeMutablePointer<CChar>.allocate(capacity: path.utf8.count + 1)
            strcpy(p, path)
            sigPath = p
        }
        let names: [Int32: String] = [
            SIGILL: "SIG=ILL\n", SIGTRAP: "SIG=TRAP\n", SIGABRT: "SIG=ABRT\n",
            SIGBUS: "SIG=BUS\n", SIGFPE: "SIG=FPE\n", SIGSEGV: "SIG=SEGV\n",
        ]
        for s in watchSignals {
            let msg = names[s] ?? "SIG=?\n"
            let p = UnsafeMutablePointer<CChar>.allocate(capacity: msg.utf8.count + 1)
            strcpy(p, msg)
            sigMsg[Int(s)] = p
            sigMsgLen[Int(s)] = msg.utf8.count
        }
        let prefix = "stage="
        let q = UnsafeMutablePointer<CChar>.allocate(capacity: prefix.utf8.count + 1)
        strcpy(q, prefix)
        stagePrefix = q
        stagePrefixLen = prefix.utf8.count
        stageBuf = UnsafeMutablePointer<CChar>.allocate(capacity: 64)
        stageLen = 0
        updateStageBuffer("boot")

        for s in watchSignals {
            signal(s, mpSignalHandler)
        }

        // ObjC NSExceptions (uncatchable from Kotlin) — persist and let the
        // runtime abort. C-function-pointer closure: captures no local state.
        NSSetUncaughtExceptionHandler { exception in
            let ud = UserDefaults.standard
            let name = exception.name.rawValue
            let reason = exception.reason ?? "(no reason)"
            let stack = exception.callStackSymbols.joined(separator: "\n")
            ud.set("ObjC NSException: \(name)\nreason: \(reason)\ncall stack:\n\(stack)",
                   forKey: CrashBox.kObjc)
            ud.synchronize()
        }

        startHeartbeat()
    }

    /* C-compatible signal handler. Order matters: persist the minimal trace,
     * then restore the default action and re-raise so the system still
     * records the death (.ips). open/write/close are async-signal-safe. */
    static func stage(_ s: String) {
        let d = UserDefaults.standard
        d.set(s, forKey: kStage)
        d.synchronize()
        updateStageBuffer(s)
    }

    static func updateStageBuffer(_ s: String) {
        if let buf = stageBuf {
            let bytes = Array(s.utf8.prefix(63))
            for (i, b) in bytes.enumerated() { buf[i] = CChar(bitPattern: b) }
            buf[bytes.count] = 0
            stageLen = bytes.count
        }
    }

    /* v3: 4 Hz heartbeat with a rolling history — a 1 s kill window is now
     * sampled 4x, so the verdict shows the last-alive instant precisely. */
    static func startHeartbeat() {
        Thread.detachNewThread {
            let start = Date()
            var hist: [String] = []
            while true {
                Thread.sleep(forTimeInterval: 0.25)
                let tMs = Int(Date().timeIntervalSince(start) * 1000)
                let availMb = Int(os_proc_available_memory() / 1_048_576)
                // mirror the current stage (written by Swift OR Kotlin) into
                // the signal-safe buffer and the heartbeat record
                let stage = UserDefaults.standard.string(forKey: kStage) ?? "boot"
                updateStageBuffer(stage)
                hist.append("\(tMs)/\(availMb)")
                if hist.count > 12 { hist.removeFirst(hist.count - 12) }
                let ud = UserDefaults.standard
                ud.set("t=\(tMs)ms avail=\(availMb)MB stage=\(stage) hist=(ms/MB) \(hist.joined(separator: " "))",
                       forKey: kHb)
                ud.synchronize()
            }
        }
    }
}

/* file-scope so it converts to a C function pointer without captures */
func mpSignalHandler(_ sig: Int32) {
    if let p = CrashBox.sigPath {
        let fd = open(p, O_WRONLY | O_CREAT | O_TRUNC, 0o644)
        if fd >= 0 {
            let idx = Int(sig)
            if idx >= 0 && idx < CrashBox.sigMsg.count, let m = CrashBox.sigMsg[idx] {
                _ = write(fd, m, CrashBox.sigMsgLen[idx])
            }
            if CrashBox.stageLen > 0, let sp = CrashBox.stagePrefix, let sb = CrashBox.stageBuf {
                _ = write(fd, sp, CrashBox.stagePrefixLen)
                _ = write(fd, sb, CrashBox.stageLen)
            }
            close(fd)
        }
    }
    signal(sig, SIG_DFL)
    raise(sig)
}
