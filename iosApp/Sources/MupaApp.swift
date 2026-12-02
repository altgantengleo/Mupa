import SwiftUI

@main
struct MupaApp: App {
    @StateObject private var audioEngine = MupaAudioEngine()
    @State private var selectedTheme: MupaThemePreset = .amber
    @State private var selectedRegion: MupaSearchRegion = .indonesia
    @State private var availableUpdate: MupaUpdateManifest?
    @State private var showUpdateSheet = false

    var body: some Scene {
        WindowGroup {
            MupaRootView(
                audioEngine: audioEngine,
                selectedTheme: $selectedTheme,
                selectedRegion: $selectedRegion,
                availableUpdate: $availableUpdate,
                showUpdateSheet: $showUpdateSheet
            )
            .preferredColorScheme(.dark)
            .task {
                await checkStartupUpdate()
            }
        }
    }

    @MainActor
    private func checkStartupUpdate() async {
        guard let manifest = await MupaStreamingClient.shared.checkUpdateManifest(),
              manifest.enabled,
              MupaAppVersion.isNewer(manifest.latestVersion, than: MupaAppVersion.current) else {
            return
        }
        availableUpdate = manifest
        showUpdateSheet = true
    }
}
