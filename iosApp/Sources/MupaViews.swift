import SwiftUI

struct MupaRootView: View {
    @ObservedObject var audioEngine: MupaAudioEngine
    @Binding var selectedTheme: MupaThemePreset
    @Binding var selectedRegion: MupaSearchRegion
    @Binding var availableUpdate: MupaUpdateManifest?
    @Binding var showUpdateSheet: Bool

    @State private var selectedTab: Int = 0
    @State private var showFullPlayer = false
    @State private var homeTracks: [MupaTrack] = []
    @State private var isLoadingHome = true

    var body: some View {
        ZStack(alignment: .bottom) {
            LinearGradient(
                colors: [selectedTheme.backgroundTop, Color(red: 0.04, green: 0.04, blue: 0.06)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()

            TabView(selection: $selectedTab) {
                MupaHomeTab(
                    tracks: homeTracks,
                    isLoading: isLoadingHome,
                    theme: selectedTheme,
                    onPlay: { list, idx in
                        audioEngine.play(tracks: list, startIndex: idx)
                    }
                )
                .tabItem { Label("Beranda", systemImage: "house.fill") }
                .tag(0)

                MupaSearchTab(
                    region: $selectedRegion,
                    theme: selectedTheme,
                    onPlay: { list, idx in
                        audioEngine.play(tracks: list, startIndex: idx)
                    }
                )
                .tabItem { Label("Cari", systemImage: "magnifyingglass") }
                .tag(1)

                MupaLibraryTab(
                    audioEngine: audioEngine,
                    theme: selectedTheme
                )
                .tabItem { Label("Pustaka", systemImage: "music.note.list") }
                .tag(2)

                MupaSettingsTab(
                    selectedTheme: $selectedTheme,
                    selectedRegion: $selectedRegion,
                    availableUpdate: $availableUpdate,
                    showUpdateSheet: $showUpdateSheet
                )
                .tabItem { Label("Pengaturan", systemImage: "gearshape.fill") }
                .tag(3)
            }
            .tint(selectedTheme.accentColor)

            if let track = audioEngine.currentTrack {
                MupaMiniPlayerPill(
                    track: track,
                    isPlaying: audioEngine.isPlaying,
                    accent: selectedTheme.accentColor,
                    onTogglePlay: { audioEngine.togglePlayPause() },
                    onNext: { audioEngine.skipNext() },
                    onExpand: { showFullPlayer = true }
                )
                .padding(.horizontal, 14)
                .padding(.bottom, 56)
            }
        }
        .sheet(isPresented: $showFullPlayer) {
            MupaFullPlayerSheet(
                audioEngine: audioEngine,
                theme: selectedTheme
            )
        }
        .sheet(isPresented: $showUpdateSheet) {
            if let manifest = availableUpdate {
                MupaUpdateSheetView(manifest: manifest, accent: selectedTheme.accentColor) {
                    showUpdateSheet = false
                }
            }
        }
        .task(id: selectedRegion) {
            isLoadingHome = true
            homeTracks = await MupaStreamingClient.shared.fetchHomeTrending(region: selectedRegion)
            isLoadingHome = false
            applyScreenshotLaunchArgsIfNeeded()
        }
    }

    private func applyScreenshotLaunchArgsIfNeeded() {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("--screenshot-tab=search") { selectedTab = 1 }
        if args.contains("--screenshot-tab=library") { selectedTab = 2 }
        if args.contains("--screenshot-tab=settings") { selectedTab = 3 }
        if args.contains("--screenshot-tab=player") {
            let list = homeTracks.isEmpty ? MupaStreamingClient.demoFallbackTracks : homeTracks
            if audioEngine.currentTrack == nil, !list.isEmpty {
                audioEngine.queue = list
                audioEngine.currentIndex = 0
            }
            showFullPlayer = true
        }
    }
}

struct MupaHomeTab: View {
    let tracks: [MupaTrack]
    let isLoading: Bool
    let theme: MupaThemePreset
    let onPlay: ([MupaTrack], Int) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("MUPA")
                                .font(.caption.weight(.bold))
                                .tracking(2)
                                .foregroundStyle(theme.accentColor)
                            Text("Dengarkan Sekarang")
                                .font(.title.bold())
                                .foregroundStyle(.white)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 8)

                    if isLoading {
                        ProgressView()
                            .tint(theme.accentColor)
                            .frame(maxWidth: .infinity, minHeight: 160)
                    } else {
                        Text("Pilihan Cepat")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 20)

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 14) {
                                ForEach(Array(tracks.prefix(10).enumerated()), id: \.element.id) { idx, track in
                                    Button {
                                        onPlay(tracks, idx)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 8) {
                                            MupaArtworkImage(urlString: track.artworkUrl, size: 142, cornerRadius: 18)
                                            Text(track.title)
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(.white)
                                                .lineLimit(1)
                                            Text(track.artistName)
                                                .font(.caption)
                                                .foregroundStyle(.white.opacity(0.66))
                                                .lineLimit(1)
                                        }
                                        .frame(width: 142, alignment: .leading)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.horizontal, 20)
                        }

                        Text("Populer Hari Ini")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 20)

                        VStack(spacing: 10) {
                            ForEach(Array(tracks.enumerated()), id: \.element.id) { idx, track in
                                MupaTrackRow(track: track) {
                                    onPlay(tracks, idx)
                                }
                            }
                        }
                        .padding(.horizontal, 20)
                    }
                }
                .padding(.bottom, 130)
            }
            .background(Color.clear)
            .navigationBarHidden(true)
        }
    }
}

struct MupaSearchTab: View {
    @Binding var region: MupaSearchRegion
    let theme: MupaThemePreset
    let onPlay: ([MupaTrack], Int) -> Void

    @State private var query = ""
    @State private var results: [MupaTrack] = []
    @State private var searching = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                HStack(spacing: 10) {
                    HStack {
                        Image(systemName: "magnifyingglass")
                            .foregroundStyle(.white.opacity(0.6))
                        TextField("Cari lagu, artis, atau album...", text: $query)
                            .foregroundStyle(.white)
                            .submitLabel(.search)
                            .onSubmit { runSearch() }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14))

                    Menu {
                        ForEach(MupaSearchRegion.allCases) { r in
                            Button(r.label) { region = r }
                        }
                    } label: {
                        Text(region.rawValue)
                            .font(.caption.bold())
                            .foregroundStyle(theme.accentColor)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(theme.accentColor.opacity(0.16), in: Capsule())
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 10)

                if searching {
                    ProgressView().tint(theme.accentColor).padding(.top, 40)
                    Spacer()
                } else if results.isEmpty {
                    VStack(spacing: 8) {
                        Image(systemName: "waveform")
                            .font(.largeTitle)
                            .foregroundStyle(theme.accentColor.opacity(0.7))
                        Text("Cari jutaan lagu dari seluruh dunia")
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.68))
                    }
                    .frame(maxHeight: .infinity)
                } else {
                    ScrollView {
                        VStack(spacing: 10) {
                            ForEach(Array(results.enumerated()), id: \.element.id) { idx, track in
                                MupaTrackRow(track: track) {
                                    onPlay(results, idx)
                                }
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.bottom, 130)
                    }
                }
            }
            .navigationTitle("Cari")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func runSearch() {
        let q = query
        Task {
            searching = true
            results = await MupaStreamingClient.shared.searchTracks(query: q, region: region)
            searching = false
        }
    }
}

struct MupaLibraryTab: View {
    @ObservedObject var audioEngine: MupaAudioEngine
    let theme: MupaThemePreset

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Favorit (\(audioEngine.favorites.count))")
                        .font(.headline)
                        .foregroundStyle(.white)
                    if audioEngine.favorites.isEmpty {
                        Text("Ketuk ikon hati di pemutar untuk menyimpan lagu favorit.")
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.62))
                    } else {
                        ForEach(Array(audioEngine.favorites.enumerated()), id: \.element.id) { idx, track in
                            MupaTrackRow(track: track) {
                                audioEngine.play(tracks: audioEngine.favorites, startIndex: idx)
                            }
                        }
                    }

                    Text("Baru Diputar")
                        .font(.headline)
                        .foregroundStyle(.white)
                        .padding(.top, 8)
                    ForEach(Array(audioEngine.recentTracks.enumerated()), id: \.element.id) { idx, track in
                        MupaTrackRow(track: track) {
                            audioEngine.play(tracks: audioEngine.recentTracks, startIndex: idx)
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)
                .padding(.bottom, 130)
            }
            .navigationTitle("Pustaka")
        }
    }
}

struct MupaSettingsTab: View {
    @Binding var selectedTheme: MupaThemePreset
    @Binding var selectedRegion: MupaSearchRegion
    @Binding var availableUpdate: MupaUpdateManifest?
    @Binding var showUpdateSheet: Bool

    @State private var updateStatus = "Siap memeriksa rilis terbaru dari GitHub"
    @State private var checking = false

    var body: some View {
        NavigationStack {
            List {
                Section("Tampilan") {
                    Picker("Tema Mupa", selection: $selectedTheme) {
                        ForEach(MupaThemePreset.allCases) { preset in
                            Text(preset.rawValue).tag(preset)
                        }
                    }
                    Picker("Wilayah Pencarian", selection: $selectedRegion) {
                        ForEach(MupaSearchRegion.allCases) { reg in
                            Text(reg.label).tag(reg)
                        }
                    }
                }

                Section("Pembaruan & Tentang") {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Mupa iOS v\(MupaAppVersion.current)")
                                .font(.headline)
                            Text(updateStatus)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button(checking ? "Cek..." : "Cek Update") {
                            Task {
                                checking = true
                                if let manifest = await MupaStreamingClient.shared.checkUpdateManifest() {
                                    if manifest.enabled && MupaAppVersion.isNewer(manifest.latestVersion, than: MupaAppVersion.current) {
                                        availableUpdate = manifest
                                        showUpdateSheet = true
                                        updateStatus = "\(manifest.tag) tersedia!"
                                    } else {
                                        updateStatus = "Sudah versi paling baru (\(manifest.tag))"
                                    }
                                } else {
                                    updateStatus = "Gagal menghubungi GitHub CDN"
                                }
                                checking = false
                            }
                        }
                        .disabled(checking)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .navigationTitle("Pengaturan")
        }
    }
}

struct MupaMiniPlayerPill: View {
    let track: MupaTrack
    let isPlaying: Bool
    let accent: Color
    let onTogglePlay: () -> Void
    let onNext: () -> Void
    let onExpand: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            MupaArtworkImage(urlString: track.artworkUrl, size: 42, cornerRadius: 10)
            VStack(alignment: .leading, spacing: 2) {
                Text(track.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                Text(track.artistName)
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.68))
                    .lineLimit(1)
            }
            Spacer()
            Button(action: onTogglePlay) {
                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                    .font(.title3)
                    .foregroundStyle(.white)
                    .frame(width: 34, height: 34)
            }
            Button(action: onNext) {
                Image(systemName: "forward.fill")
                    .font(.subheadline)
                    .foregroundStyle(.white.opacity(0.86))
                    .frame(width: 30, height: 30)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20))
        .overlay(
            RoundedRectangle(cornerRadius: 20)
                .stroke(accent.opacity(0.28), lineWidth: 1)
        )
        .onTapGesture(perform: onExpand)
    }
}

struct MupaFullPlayerSheet: View {
    @ObservedObject var audioEngine: MupaAudioEngine
    let theme: MupaThemePreset
    @State private var showLyrics = false

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [theme.accentColor.opacity(0.32), theme.backgroundTop, .black],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            if let track = audioEngine.currentTrack {
                VStack(spacing: 22) {
                    Capsule()
                        .fill(.white.opacity(0.3))
                        .frame(width: 40, height: 4)
                        .padding(.top, 12)

                    if showLyrics {
                        ScrollView {
                            VStack(alignment: .leading, spacing: 14) {
                                if audioEngine.lyrics.isEmpty {
                                    Text("Lirik belum tersedia untuk lagu ini.")
                                        .foregroundStyle(.white.opacity(0.65))
                                } else {
                                    ForEach(audioEngine.lyrics) { line in
                                        let isActive = line.timestampSec <= audioEngine.currentTime
                                        Text(line.text)
                                            .font(.title3.weight(isActive ? .bold : .medium))
                                            .foregroundStyle(isActive ? .white : .white.opacity(0.45))
                                            .onTapGesture {
                                                if line.timestampSec > 0 {
                                                    audioEngine.seek(to: line.timestampSec)
                                                }
                                            }
                                    }
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 24)
                        }
                        .frame(maxHeight: 330)
                    } else {
                        MupaArtworkImage(urlString: track.artworkUrl, size: 300, cornerRadius: 24)
                            .shadow(color: .black.opacity(0.45), radius: 24, y: 12)
                    }

                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(track.title)
                                .font(.title2.bold())
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Text(track.artistName)
                                .font(.subheadline)
                                .foregroundStyle(.white.opacity(0.72))
                                .lineLimit(1)
                        }
                        Spacer()
                        Button {
                            audioEngine.toggleFavorite(track)
                        } label: {
                            Image(systemName: audioEngine.isFavorite(track) ? "heart.fill" : "heart")
                                .font(.title2)
                                .foregroundStyle(audioEngine.isFavorite(track) ? theme.accentColor : .white.opacity(0.8))
                        }
                    }
                    .padding(.horizontal, 26)

                    VStack(spacing: 6) {
                        Slider(
                            value: Binding(
                                get: { audioEngine.currentTime },
                                set: { audioEngine.seek(to: $0) }
                            ),
                            in: 0...max(audioEngine.duration, 1)
                        )
                        .tint(.white)
                        HStack {
                            Text(formatTime(audioEngine.currentTime))
                            Spacer()
                            Text(formatTime(audioEngine.duration))
                        }
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(.white.opacity(0.65))
                    }
                    .padding(.horizontal, 26)

                    HStack(spacing: 34) {
                        Button { audioEngine.isShuffle.toggle() } label: {
                            Image(systemName: "shuffle")
                                .foregroundStyle(audioEngine.isShuffle ? theme.accentColor : .white.opacity(0.7))
                        }
                        Button { audioEngine.skipPrevious() } label: {
                            Image(systemName: "backward.fill")
                                .font(.title)
                                .foregroundStyle(.white)
                        }
                        Button { audioEngine.togglePlayPause() } label: {
                            Image(systemName: audioEngine.isPlaying ? "pause.fill" : "play.fill")
                                .font(.title)
                                .foregroundStyle(.black)
                                .frame(width: 68, height: 68)
                                .background(.white, in: Circle())
                        }
                        Button { audioEngine.skipNext() } label: {
                            Image(systemName: "forward.fill")
                                .font(.title)
                                .foregroundStyle(.white)
                        }
                        Button { audioEngine.repeatOne.toggle() } label: {
                            Image(systemName: audioEngine.repeatOne ? "repeat.1" : "repeat")
                                .foregroundStyle(audioEngine.repeatOne ? theme.accentColor : .white.opacity(0.7))
                        }
                    }

                    Button {
                        withAnimation(.easeInOut(duration: 0.22)) {
                            showLyrics.toggle()
                        }
                    } label: {
                        Label(showLyrics ? "Sampul" : "Lirik Sinkron", systemImage: showLyrics ? "photo" : "quote.bubble")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(.ultraThinMaterial, in: Capsule())
                    }

                    Spacer()
                }
            }
        }
    }

    private func formatTime(_ sec: Double) -> String {
        let total = max(0, Int(sec))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}

struct MupaUpdateSheetView: View {
    let manifest: MupaUpdateManifest
    let accent: Color
    let onDismiss: () -> Void
    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(manifest.title)
                .font(.title3.bold())
            Text("v\(MupaAppVersion.current) → \(manifest.tag)")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(accent)

            if !manifest.changelog.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(manifest.changelog, id: \.self) { item in
                        Text("• \(item)")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14))
            }

            if let altSource = manifest.altStoreSourceUrl,
               let encoded = altSource.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
               let altUrl = URL(string: "altstore://source?url=\(encoded)") {
                Button {
                    openURL(altUrl)
                } label: {
                    Text("Perbarui lewat AltStore / SideStore")
                        .font(.headline)
                        .foregroundStyle(.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(accent, in: Capsule())
                }
            }

            HStack(spacing: 12) {
                if !manifest.forceUpdate {
                    Button("Nanti", action: onDismiss)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(.ultraThinMaterial, in: Capsule())
                }
                if let url = URL(string: manifest.ipaUrl ?? manifest.releasePageUrl) {
                    Button("Unduh .ipa") {
                        openURL(url)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(.white.opacity(0.14), in: Capsule())
                }
            }
        }
        .padding(22)
        .presentationDetents([.medium])
    }
}

struct MupaTrackRow: View {
    let track: MupaTrack
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                MupaArtworkImage(urlString: track.artworkUrl, size: 50, cornerRadius: 11)
                VStack(alignment: .leading, spacing: 3) {
                    Text(track.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.white)
                        .lineLimit(1)
                    Text(track.artistName)
                        .font(.caption)
                        .foregroundStyle(.white.opacity(0.64))
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: "play.circle.fill")
                    .font(.title3)
                    .foregroundStyle(.white.opacity(0.65))
            }
            .padding(8)
            .background(.white.opacity(0.05), in: RoundedRectangle(cornerRadius: 14))
        }
        .buttonStyle(.plain)
    }
}

struct MupaArtworkImage: View {
    let urlString: String?
    let size: CGFloat
    let cornerRadius: CGFloat

    var body: some View {
        Group {
            if let urlString, let url = URL(string: urlString) {
                AsyncImage(url: url) { phase in
                    switch phase {
                    case .success(let image):
                        image.resizable().scaledToFill()
                    default:
                        placeholder
                    }
                }
            } else {
                placeholder
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
    }

    private var placeholder: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 0.22, green: 0.16, blue: 0.20), Color(red: 0.10, green: 0.10, blue: 0.14)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            Image(systemName: "music.note")
                .foregroundStyle(.white.opacity(0.5))
        }
    }
}
