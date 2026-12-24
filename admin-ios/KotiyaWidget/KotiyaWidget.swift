import WidgetKit
import SwiftUI

/// v2.2.1 小组件实时数据：直接拉公开留言接口（匿名可读，与 App 内一致），
/// 显示留言总数 + 最新一条；每 30 分钟刷新。拉不到就明说，不显示假数。
struct Entry: TimelineEntry {
    let date: Date
    var messageCount: Int? = nil
    var latest: String? = nil
    var isPlaceholder: Bool = false  // 预览占位不冒充拉取失败
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry { Entry(date: Date(), isPlaceholder: true) }
    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        fetch { completion($0) }
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        fetch { entry in
            completion(Timeline(entries: [entry],
                                policy: .after(Date().addingTimeInterval(1800))))
        }
    }
    private func fetch(_ done: @escaping (Entry) -> Void) {
        // publishable key，公开设计，RLS 守护（与主 App 相同）
        let anonKey = "sb_publishable_N9uKbceVZGmv79sWJAgISA_mEmyIrzm"
        guard let url = URL(string: "https://zfiadjblxybzfgqmdsby.supabase.co/rest/v1/guestbook?select=name,text&order=created_at.desc&limit=1") else {
            done(Entry(date: Date())); return
        }
        var req = URLRequest(url: url)
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + anonKey, forHTTPHeaderField: "Authorization")
        req.setValue("count=exact", forHTTPHeaderField: "Prefer")
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            var entry = Entry(date: Date())
            // HTTP 非 2xx 直接算失败，不拿错误 body 凑数
            guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                done(entry); return
            }
            if let range = http.value(forHTTPHeaderField: "Content-Range"),
               let total = range.split(separator: "/").last, let n = Int(total) {
                entry.messageCount = n
            }
            if let data,
               let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
               let first = arr.first,
               let name = first["name"] as? String, let text = first["text"] as? String {
                entry.latest = "\(name)：\(text)"
            }
            done(entry)
        }.resume()
    }
}

struct KotiyaWidgetView: View {
    let entry: Entry
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("KO. TIYA.").font(.headline.bold()).foregroundStyle(.white)
            if entry.isPlaceholder {
                Text("— 条留言").font(.title3.bold()).foregroundStyle(.gray)
            } else if let n = entry.messageCount {
                Text("\(n) 条留言")
                    .font(.title3.bold())
                    .foregroundStyle(Color(red: 1, green: 0.54, blue: 0.54))
            } else {
                Text("留言数拉取失败")
                    .font(.caption).foregroundStyle(.gray)
            }
            Text(entry.isPlaceholder ? "加载中…" : (entry.latest ?? "查看留言"))
                .font(.caption2).foregroundStyle(.gray)
                .lineLimit(2)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .containerBackground(Color(red: 0.14, green: 0.14, blue: 0.15), for: .widget)
        .widgetURL(URL(string: "kotiya-admin://messages"))
    }
}

@main
struct KotiyaWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "KotiyaWidget", provider: Provider()) { entry in
            KotiyaWidgetView(entry: entry)
        }
        .configurationDisplayName("kotiya 管理后台")
        .description("留言总数与最新留言")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
