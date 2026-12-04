import SwiftUI
import ComposeApp

/* MetroPulse — Scriptura music tools, native iOS shell around the shared
 * Compose Multiplatform UI (same design as the web app). */

@main
struct MetroPulseApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRoot()
                .ignoresSafeArea(.all)
        }
    }
}

struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
    }
}
