import AVFoundation
import Foundation
import MediaPlayer

@MainActor
final class MupaAudioEngine: ObservableObject {
    @Published var queue: [MupaTrack] = []
    @Published var currentIndex: Int = 0
    @Published var isPlaying: Bool = false
    @Published var currentTime: Double = 0
    @Published var duration: Double = 1
    @Published var isShuffle: Bool = false
    @Published var repeatOne: Bool = false
    @Published var lyrics: [MupaLyricsLine] = []
    @Published var favorites: [MupaTrack] = []
    @Published var recentTracks: [MupaTrack] = []

    var currentTrack: MupaTrack? {
        guard queue.indices.contains(currentIndex) else { return nil }
        return queue[currentIndex]
    }

    private let player = AVPlayer()
    private var timeObserver: Any?
    private let favoritesKey = "mupa_ios_favorites"

    init() {
        loadFavorites()
        configureAudioSession()
        configureRemoteCommands()
        observePlaybackTime()
    }

    func play(tracks: [MupaTrack], startIndex: Int) {
        guard tracks.indices.contains(startIndex) else { return }
        queue = tracks
        currentIndex = startIndex
        loadAndPlayCurrent()
    }

    func togglePlayPause() {
        guard currentTrack != nil else { return }
        if isPlaying {
            player.pause()
            isPlaying = false
        } else {
            player.play()
            isPlaying = true
        }
        updateNowPlayingInfo()
    }

    func skipNext() {
        guard !queue.isEmpty else { return }
        if isShuffle, queue.count > 1 {
            var next = Int.random(in: 0..<queue.count)
            if next == currentIndex { next = (currentIndex + 1) % queue.count }
            currentIndex = next
        } else {
            currentIndex = (currentIndex + 1) % queue.count
        }
        loadAndPlayCurrent()
    }

    func skipPrevious() {
        guard !queue.isEmpty else { return }
        if currentTime > 3 {
            seek(to: 0)
            return
        }
        currentIndex = (currentIndex - 1 + queue.count) % queue.count
        loadAndPlayCurrent()
    }

    func seek(to seconds: Double) {
        let clamped = max(0, min(seconds, max(duration, 1)))
        let cm = CMTime(seconds: clamped, preferredTimescale: 600)
        player.seek(to: cm)
        currentTime = clamped
        updateNowPlayingInfo()
    }

    func toggleFavorite(_ track: MupaTrack) {
        if let idx = favorites.firstIndex(where: { $0.id == track.id }) {
            favorites.remove(at: idx)
        } else {
            favorites.insert(track, at: 0)
        }
        saveFavorites()
    }

    func isFavorite(_ track: MupaTrack) -> Bool {
        favorites.contains(where: { $0.id == track.id })
    }

    private func loadAndPlayCurrent() {
        guard let track = currentTrack else { return }
        duration = max(track.durationSec, 1)
        currentTime = 0
        lyrics = []
        recordRecent(track)

        if let url = URL(string: track.streamUrl), !track.streamUrl.isEmpty {
            let item = AVPlayerItem(url: url)
            NotificationCenter.default.removeObserver(self, name: .AVPlayerItemDidPlayToEndTime, object: nil)
            NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: item,
                queue: .main
            ) { [weak self] _ in
                Task { @MainActor in
                    guard let self else { return }
                    if self.repeatOne {
                        self.seek(to: 0)
                        self.player.play()
                    } else {
                        self.skipNext()
                    }
                }
            }
            player.replaceCurrentItem(with: item)
            player.play()
            isPlaying = true
        } else {
            isPlaying = false
        }
        updateNowPlayingInfo()

        Task {
            let fetched = await MupaStreamingClient.shared.fetchSyncedLyrics(
                title: track.title,
                artist: track.artistName
            )
            if self.currentTrack?.id == track.id {
                self.lyrics = fetched
            }
        }
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .default, options: [])
        try? session.setActive(true)
    }

    private func configureRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlayPause() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlayPause() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.skipNext() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.skipPrevious() }
            return .success
        }
    }

    private func observePlaybackTime() {
        let interval = CMTime(seconds: 0.35, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] cm in
            Task { @MainActor in
                guard let self, self.isPlaying else { return }
                let sec = cm.seconds
                if sec.isFinite && sec >= 0 {
                    self.currentTime = sec
                }
                if let itemDur = self.player.currentItem?.duration.seconds, itemDur.isFinite && itemDur > 0 {
                    self.duration = itemDur
                }
            }
        }
    }

    private func updateNowPlayingInfo() {
        guard let track = currentTrack else { return }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: track.artistName,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: currentTime,
            MPMediaItemPropertyPlaybackDuration: duration,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if let album = track.albumTitle {
            info[MPMediaItemPropertyAlbumTitle] = album
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    private func recordRecent(_ track: MupaTrack) {
        recentTracks.removeAll { $0.id == track.id }
        recentTracks.insert(track, at: 0)
        if recentTracks.count > 25 { recentTracks.removeLast() }
    }

    private func saveFavorites() {
        if let data = try? JSONEncoder().encode(favorites) {
            UserDefaults.standard.set(data, forKey: favoritesKey)
        }
    }

    private func loadFavorites() {
        if let data = UserDefaults.standard.data(forKey: favoritesKey),
           let decoded = try? JSONDecoder().decode([MupaTrack].self, from: data) {
            favorites = decoded
        }
    }
}
