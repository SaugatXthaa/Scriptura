import Foundation
import UIKit

/* MetroPulse crash black box (Swift side).
 *
 * Captures ObjC NSExceptions — which Kotlin try/catch CANNOT see — into
 * NSUserDefaults so the app can report them at the next launch. Also tracks
 * the lifecycle stage ("boot" / "active" / "suspended") so the app can tell
 * an app-level crash apart from the process being terminated externally
 * (expired/revoked provisioning profile validation, watchdog, memory kill):
 * a leftover foreground stage with no crash keys = external termination.
 *
 * Everything must be crash-safe: plain NSUserDefaults + synchronize, no
 * dependencies on the Kotlin runtime. */

enum CrashBox {
    static let kObjc = "mp_crash_objc"
    static let kStage = "mp_stage"
    static let kPrevStage = "mp_prev_stage"

    static func install() {
        let d = UserDefaults.standard
        // hand the previous run's stage to the app (forensic verdict input)
        if let prev = d.string(forKey: kStage) {
            d.set(prev, forKey: kPrevStage)
        } else {
            d.removeObject(forKey: kPrevStage)
        }
        d.set("boot", forKey: kStage)
        d.synchronize()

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
    }

    static func stage(_ s: String) {
        let d = UserDefaults.standard
        d.set(s, forKey: kStage)
        d.synchronize()
    }
}
