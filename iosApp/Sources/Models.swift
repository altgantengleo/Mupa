import SwiftUI

enum MupaThemePreset: String, CaseIterable, Identifiable {
    case frosted = "Frosted"
    case liquid = "Liquid"
    case amber = "Amber"

    var id: String { rawValue }

    var accentColor: Color {
        switch self {
        case .frosted: return Color(red: 0.78, green: 0.86, blue: 0.96)
        case .liquid:  return Color(red: 0.56, green: 0.78, blue: 1.00)
        case .amber:   return Color(red: 1.00, green: 0.35, blue: 0.24)
        }
    }

    var backgroundTop: Color {
        switch self {
        case .frosted: return Color(red: 0.08, green: 0.10, blue: 0.13)
        case .liquid:  return Color(red: 0.04, green: 0.06, blue: 0.10)
        case .amber:   return Color(red: 0.12, green: 0.07, blue: 0.06)
        }
    }
}

enum MupaSearchRegion: String, CaseIterable, Identifiable {
    case indonesia = "ID"
    case global = "US"
    case japan = "JP"
    case korea = "KR"
    case malaysia = "MY"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .indonesia: return "Indonesia"
        case .global: return "Global"
        case .japan: return "Jepang"
        case .korea: return "Korea"
        case .malaysia: return "Malaysia"
        }
    }

    var defaultQuery: String {
        switch self {
        case .indonesia: return "lagu hits indonesia"
        case .global: return "global top pop hits"
        case .japan: return "jpop hits"
        case .korea: return "kpop hits"
        case .malaysia: return "lagu malaysia hits"
        }
    }
}

struct MupaTrack: Identifiable, Codable, Equatable, Hashable {
    let id: String
    let title: String
    let artistName: String
    let albumTitle: String?
    let artworkUrl: String?
    let streamUrl: String
    let durationSec: Double
}

struct MupaLyricsLine: Identifiable, Equatable {
    let id: Int
    let timestampSec: Double
    let text: String
}

struct MupaUpdateManifest: Equatable {
    let enabled: Bool
    let forceUpdate: Bool
    let latestVersion: String
    let tag: String
    let title: String
    let changelog: [String]
    let ipaUrl: String?
    let altStoreSourceUrl: String?
    let releasePageUrl: String
}

enum MupaAppVersion {
    static var current: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "2.5.0"
    }

    static func isNewer(_ remote: String, than local: String) -> Bool {
        let r = parse(remote)
        let l = parse(local)
        guard !r.isEmpty, !l.isEmpty else { return false }
        let count = max(r.count, l.count)
        for i in 0..<count {
            let rv = i < r.count ? r[i] : 0
            let lv = i < l.count ? l[i] : 0
            if rv != lv { return rv > lv }
        }
        return false
    }

    private static func parse(_ raw: String) -> [Int] {
        let cleaned = raw
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "v", with: "", options: [.anchored, .caseInsensitive])
            .split(separator: "-").first.map(String.init) ?? ""
        return cleaned.split(separator: ".").compactMap { Int($0) }
    }
}
