import Foundation

actor MupaStreamingClient {
    static let shared = MupaStreamingClient()

    private let session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 10
        cfg.timeoutIntervalForResource = 20
        return URLSession(configuration: cfg)
    }()

    private let updateManifestUrls = [
        "https://cdn.jsdelivr.net/gh/altgantengleo/Mupa@main/update.json",
        "https://raw.githubusercontent.com/altgantengleo/Mupa/main/update.json",
    ]

    func searchTracks(query: String, region: MupaSearchRegion) async -> [MupaTrack] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }

        async let audiusResults = searchAudius(query: trimmed)
        async let itunesResults = searchItunes(query: trimmed, country: region.rawValue)

        let combined = await audiusResults + itunesResults
        var seen = Set<String>()
        return combined.filter { track in
            let key = "\(track.title.lowercased())|\(track.artistName.lowercased())"
            return seen.insert(key).inserted
        }
    }

    func fetchHomeTrending(region: MupaSearchRegion) async -> [MupaTrack] {
        let tracks = await searchTracks(query: region.defaultQuery, region: region)
        if !tracks.isEmpty { return tracks }
        return Self.demoFallbackTracks
    }

    func fetchSyncedLyrics(title: String, artist: String) async -> [MupaLyricsLine] {
        var comps = URLComponents(string: "https://lrclib.net/api/search")
        comps?.queryItems = [
            URLQueryItem(name: "track_name", value: title),
            URLQueryItem(name: "artist_name", value: artist),
        ]
        guard let url = comps?.url else { return [] }
        do {
            let (data, _) = try await session.data(from: url)
            guard let list = try JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
                return []
            }
            for item in list {
                if let synced = item["syncedLyrics"] as? String, !synced.isEmpty {
                    let parsed = parseLrc(synced)
                    if !parsed.isEmpty { return parsed }
                }
            }
            if let plain = list.first?["plainLyrics"] as? String, !plain.isEmpty {
                return plain
                    .components(separatedBy: .newlines)
                    .filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
                    .enumerated()
                    .map { MupaLyricsLine(id: $0.offset, timestampSec: 0, text: $0.element) }
            }
        } catch {
            return []
        }
        return []
    }

    func checkUpdateManifest() async -> MupaUpdateManifest? {
        for rawUrl in updateManifestUrls {
            guard let url = URL(string: rawUrl) else { continue }
            do {
                let (data, response) = try await session.data(from: url)
                guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                    continue
                }
                guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                    continue
                }
                let enabled = obj["enabled"] as? Bool ?? true
                let forceUpdate = obj["forceUpdate"] as? Bool ?? false
                let latestVersion = obj["latestVersion"] as? String ?? ""
                guard !latestVersion.isEmpty else { continue }
                let tag = (obj["tag"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "v\(latestVersion)"
                let title = (obj["title"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Mupa \(tag)"
                let changelog = obj["changelog"] as? [String] ?? []
                let iosObj = obj["ios"] as? [String: Any]
                let releasePage = obj["releasePageUrl"] as? String
                    ?? "https://github.com/altgantengleo/Mupa/releases"

                return MupaUpdateManifest(
                    enabled: enabled,
                    forceUpdate: forceUpdate,
                    latestVersion: latestVersion,
                    tag: tag,
                    title: title,
                    changelog: changelog,
                    ipaUrl: iosObj?["ipaUrl"] as? String,
                    altStoreSourceUrl: iosObj?["altStoreSourceUrl"] as? String,
                    releasePageUrl: releasePage
                )
            } catch {
                continue
            }
        }
        return nil
    }

    private func searchItunes(query: String, country: String) async -> [MupaTrack] {
        var comps = URLComponents(string: "https://itunes.apple.com/search")
        comps?.queryItems = [
            URLQueryItem(name: "term", value: query),
            URLQueryItem(name: "country", value: country),
            URLQueryItem(name: "entity", value: "song"),
            URLQueryItem(name: "limit", value: "20"),
        ]
        guard let url = comps?.url else { return [] }
        do {
            let (data, _) = try await session.data(from: url)
            guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let items = root["results"] as? [[String: Any]] else { return [] }
            return items.compactMap { item in
                guard let trackId = item["trackId"] as? Int,
                      let title = item["trackName"] as? String,
                      let artist = item["artistName"] as? String,
                      let preview = item["previewUrl"] as? String, !preview.isEmpty else {
                    return nil
                }
                let rawArt = item["artworkUrl100"] as? String
                let hiResArt = rawArt?.replacingOccurrences(of: "100x100bb", with: "600x600bb")
                let durMs = item["trackTimeMillis"] as? Double ?? 30_000
                return MupaTrack(
                    id: "itunes_\(trackId)",
                    title: title,
                    artistName: artist,
                    albumTitle: item["collectionName"] as? String,
                    artworkUrl: hiResArt,
                    streamUrl: preview,
                    durationSec: max(30, durMs / 1000.0)
                )
            }
        } catch {
            return []
        }
    }

    private func searchAudius(query: String) async -> [MupaTrack] {
        var comps = URLComponents(string: "https://discoveryprovider.audius.co/v1/tracks/search")
        comps?.queryItems = [
            URLQueryItem(name: "query", value: query),
            URLQueryItem(name: "app_name", value: "Mupa"),
        ]
        guard let url = comps?.url else { return [] }
        do {
            let (data, _) = try await session.data(from: url)
            guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let items = root["data"] as? [[String: Any]] else { return [] }
            return items.prefix(8).compactMap { item in
                guard let id = item["id"] as? String,
                      let title = item["title"] as? String,
                      let user = item["user"] as? [String: Any],
                      let artist = user["name"] as? String else { return nil }
                let artworkDict = item["artwork"] as? [String: Any]
                let art = artworkDict?["480x480"] as? String ?? artworkDict?["150x150"] as? String
                let dur = item["duration"] as? Double ?? 180
                let streamUrl = "https://discoveryprovider.audius.co/v1/tracks/\(id)/stream?app_name=Mupa"
                return MupaTrack(
                    id: "audius_\(id)",
                    title: title,
                    artistName: artist,
                    albumTitle: nil,
                    artworkUrl: art,
                    streamUrl: streamUrl,
                    durationSec: dur
                )
            }
        } catch {
            return []
        }
    }

    private func parseLrc(_ lrc: String) -> [MupaLyricsLine] {
        let pattern = #"\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\](.*)"#
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return [] }
        var lines: [MupaLyricsLine] = []
        for (idx, rawLine) in lrc.components(separatedBy: .newlines).enumerated() {
            let nsLine = rawLine as NSString
            let range = NSRange(location: 0, length: nsLine.length)
            guard let match = regex.firstMatch(in: rawLine, range: range),
                  match.numberOfRanges >= 5 else { continue }
            let mins = Double(nsLine.substring(with: match.range(at: 1))) ?? 0
            let secs = Double(nsLine.substring(with: match.range(at: 2))) ?? 0
            let fracStr = match.range(at: 3).location != NSNotFound ? nsLine.substring(with: match.range(at: 3)) : "0"
            let frac = (Double(fracStr) ?? 0) / (fracStr.count == 3 ? 1000.0 : 100.0)
            let text = nsLine.substring(with: match.range(at: 4)).trimmingCharacters(in: .whitespaces)
            if !text.isEmpty {
                lines.append(MupaLyricsLine(id: idx, timestampSec: mins * 60 + secs + frac, text: text))
            }
        }
        return lines.sorted { $0.timestampSec < $1.timestampSec }
    }

    static let demoFallbackTracks: [MupaTrack] = [
        MupaTrack(
            id: "demo_1",
            title: "Midnight Aurora",
            artistName: "Mupa Studio",
            albumTitle: "Ultra Dynamic Sessions",
            artworkUrl: nil,
            streamUrl: "",
            durationSec: 214
        ),
        MupaTrack(
            id: "demo_2",
            title: "Snowman Wave",
            artistName: "Mupa Ambient",
            albumTitle: "LARP Editions",
            artworkUrl: nil,
            streamUrl: "",
            durationSec: 192
        ),
    ]
}
