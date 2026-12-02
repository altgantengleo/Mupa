import SwiftUI
import MupaShared

@main
struct MupaApp: App {
    var body: some Scene {
        WindowGroup {
            MupaComposeHostView()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

private struct MupaComposeHostView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
