import CryptoKit
import Foundation
import Security
import UserNotifications
import WebKit

struct DriveFile: Identifiable, Codable, Equatable {
    let name: String
    /// Storage list returns id == nil for folders (e.g. avatars/).
    let fileId: String?
    let metadata: Metadata?
    struct Metadata: Codable, Equatable { let size: Int64?; let mimetype: String? }
    var size: Int64 { metadata?.size ?? 0 }
    var id: String { name }
    var isTrash: Bool { name.hasPrefix("trash/") || name.contains("/trash/") }
    var isProtected: Bool {
        name.hasPrefix("anki/") || name.hasPrefix("avatars/")
            || name.contains("/anki/") || name.contains("/avatars/")
            || ["gate.mp4", "gate-v2.mp4", "gate-v3.mp4"]
                .contains((name as NSString).lastPathComponent)
    }
    enum CodingKeys: String, CodingKey { case name; case fileId = "id"; case metadata }
}

struct GuestMessage: Identifiable, Codable {
    let id: Int
    let name: String
    let text: String
    let created_at: String
    private static let isoFrac: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()
    private static let isoPlain = ISO8601DateFormatter()
    private static let outFmt: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f
    }()
    var dateText: String {
        guard let d = Self.isoFrac.date(from: created_at) ?? Self.isoPlain.date(from: created_at) else {
            return created_at
        }
        return Self.outFmt.string(from: d)
    }
}

struct AdminUser: Identifiable, Codable {
    let account: String?; let display_name: String?; let kind: String?
    let is_admin: Bool?; let created_at: String?; let last_sign_in_at: String?
    let perm_drive: Bool?; let perm_drive_upload: Bool?; let perm_study: Bool?
    /// v2.3.3：后端若返回 uid（id/user_id/uid 任一），按它匹配 <uid>/files、<uid>/anki；
    /// 没返回就退回账号名/显示名匹配，匹配不到界面明说，不假装。
    let authId: String?; let user_id: String?; let uid: String?
    enum CodingKeys: String, CodingKey {
        case account, display_name, kind, is_admin, created_at, last_sign_in_at
        case perm_drive, perm_drive_upload, perm_study, user_id, uid
        case authId = "id"
    }
    var id: String { authId ?? user_id ?? uid ?? account ?? display_name ?? "unknown-\(created_at ?? "no-date")" }
    var name: String { display_name ?? account ?? "未命名" }
    var uidCandidates: [String] { [authId, user_id, uid].compactMap { $0 }.filter { !$0.isEmpty } }
}

/// 前台也展示新留言横幅（默认前台不展示，等于没通知）。
final class NotifyDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotifyDelegate()
    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                willPresent notification: UNNotification) async
        -> UNNotificationPresentationOptions { [.banner, .sound, .badge] }
}

@MainActor
final class AdminStore: ObservableObject {
    // Public Supabase config (publishable key, guarded by RLS).
    private let base = "https://zfiadjblxybzfgqmdsby.supabase.co"
    private let anonKey = "sb_publishable_N9uKbceVZGmv79sWJAgISA_mEmyIrzm"

    /// v2.2.1：token 真从 Keychain 读（v2.2.0 只写不读，重开 App 会掉登录）；
    /// 旧版 UserDefaults 里的 token 首次启动自动迁入 Keychain 并清除明文。
    @Published var token: String? = AdminStore.loadToken()
    private static func loadToken() -> String? {
        if let t = Keychain.get("adminToken") { return t }
        if let old = UserDefaults.standard.string(forKey: "adminToken") {
            // 迁移写入成功才删明文，失败保留旧值下次重试
            if Keychain.set(old, key: "adminToken") {
                UserDefaults.standard.removeObject(forKey: "adminToken")
            }
            return old
        }
        return nil
    }
    @Published var email: String = UserDefaults.standard.string(forKey: "adminEmail") ?? ""
    @Published var messages: [GuestMessage] = []
    @Published var messageTotal: Int = 0
    private var messageLoadSeq = 0  // 竞态序号：旧请求晚返回不覆盖新数据
    @Published var announcement: String = ""
    @Published var gateEnabled: Bool = true
    private var gateLoadedValue: Bool?
    @Published var driveFiles: [DriveFile] = []
    @Published var ankiFiles: [DriveFile] = []
    @Published var pageVersion: String = "—"
    @Published var avatarFiles: [DriveFile] = []
    @Published var allUsers: [AdminUser] = []
    @Published var usersError: String?
    private var usersLoadSeq = 0
    private var announcementLoadSeq = 0
    private var driveLoadSeq = 0
    @Published var busy = false
    @Published var errorText: String?  // 仅登录/会话级错误
    // 模块级错误（不串页，成功即清）
    @Published var messagesError: String?
    @Published var announcementError: String?
    @Published var driveError: String?
    @Published var settingsError: String?
    // 加载状态：区分加载中/失败/真空
    @Published var messagesLoading = false
    @Published var messagesLoaded = false
    @Published var announcementLoading = false
    @Published var announcementLoaded = false
    @Published var driveLoading = false
    @Published var driveLoaded = false
    @Published var usersLoading = false
    @Published var usersLoaded = false
    @Published var gateLoaded = false

    /// v2.3.3：有效 token 直接进后台，不再每次冷启动闪验证页；
    /// 只有 token 过期/临近过期才走复验（刷新+管理员校验）。
    /// 安全取舍：被降权后最迟在 token 过期或下次后台刷新拉用户列表 403 时被踢，
    /// 换来每次打开秒进；面容锁仍按用户设置（默认关）。
    @Published var sessionValidated: Bool = false
    @Published var cacheSavedAt: Date?
    private static let cacheTimeFmt: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f
    }()
    var cacheText: String? {
        guard let d = cacheSavedAt else { return nil }
        return "\(Self.cacheTimeFmt.string(from: d)) 缓存，更新中…"
    }
    @Published var validatingSession = false
    @Published var sessionValidationError: String?
    private var sessionSeq = 0  // 会话代次：退出/换号后旧刷新/旧请求结果作废
    var isLoggedIn: Bool { token != nil && sessionValidated }
    init() {
        UNUserNotificationCenter.current().delegate = NotifyDelegate.shared
        if let token, !Self.tokenExpiredOrNear(token) {
            sessionValidated = true  // 有效会话秒进，数据先读缓存再后台刷新
            loadCache()
        } else {
            sessionValidated = false
        }
    }

    /// 解析 JWT exp（不验签，只判过期；真伪由服务端请求把关）。
    static func tokenExpiredOrNear(_ jwt: String) -> Bool {
        let parts = jwt.split(separator: ".")
        guard parts.count == 3 else { return true }
        var b64 = String(parts[1])
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        while b64.count % 4 != 0 { b64 += "=" }
        guard let data = Data(base64Encoded: b64),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let exp = (obj["exp"] as? NSNumber)?.doubleValue else { return true }
        return exp < Date().timeIntervalSince1970 + 60
    }

    // MARK: - 本地持久缓存（进页先显示，后台刷新覆盖；退出即删）
    private struct CacheSnapshot: Codable {
        var messages: [GuestMessage]; var messageTotal: Int
        var announcement: String; var allUsers: [AdminUser]
        var driveFiles: [DriveFile]; var ankiFiles: [DriveFile]
        var avatarFiles: [DriveFile]; var pageVersion: String
        var gateEnabled: Bool; var savedAt: Date
    }
    private static var cacheURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("kotiya-admin-cache.json")
    }
    private func loadCache() {
        guard let data = try? Data(contentsOf: Self.cacheURL),
              let s = try? JSONDecoder().decode(CacheSnapshot.self, from: data) else { return }
        messages = s.messages; messageTotal = s.messageTotal
        announcement = s.announcement  // 只显示，announcementLoaded 仍 false，刷新成功前不能发布防覆盖
        allUsers = s.allUsers
        driveFiles = s.driveFiles; ankiFiles = s.ankiFiles; avatarFiles = s.avatarFiles
        pageVersion = s.pageVersion; gateEnabled = s.gateEnabled
        messagesLoaded = true; usersLoaded = true; driveLoaded = true
        cacheSavedAt = s.savedAt
    }
    func saveCache() {
        guard token != nil else { return }
        let s = CacheSnapshot(messages: messages, messageTotal: messageTotal,
                              announcement: announcement, allUsers: allUsers,
                              driveFiles: driveFiles, ankiFiles: ankiFiles,
                              avatarFiles: avatarFiles, pageVersion: pageVersion,
                              gateEnabled: gateEnabled, savedAt: Date())
        let url = Self.cacheURL
        cacheSavedAt = s.savedAt
        Task.detached(priority: .utility) {
            if let data = try? JSONEncoder().encode(s) {
                try? data.write(to: url, options: .atomic)
            }
        }
    }
    private func clearCache() {
        try? FileManager.default.removeItem(at: Self.cacheURL)
        cacheSavedAt = nil
    }

    /// v2.3.4：清内存数据（换号/被踢/退出共用），防上一账号数据串号显示。
    private func clearInMemoryData() {
        messages = []; messageTotal = 0; announcement = ""
        gateEnabled = true; gateLoadedValue = nil
        driveFiles = []; ankiFiles = []; avatarFiles = []
        pageVersion = "—"; allUsers = []
        usersError = nil; messagesError = nil; announcementError = nil
        driveError = nil; settingsError = nil
        messagesLoading = false; messagesLoaded = false
        announcementLoading = false; announcementLoaded = false
        driveLoading = false; driveLoaded = false
        usersLoading = false; usersLoaded = false
        gateLoaded = false
    }

    /// v2.3.4：会话被服务端踢掉（401 且刷新被明确拒绝）时，持久缓存+内存一起清，
    /// 不留上一账号留言/用户/文件名在登录页背后、也不在下次冷启动闪现。
    private func expireSession(message: String) {
        sessionSeq += 1
        messageLoadSeq += 1; driveLoadSeq += 1
        announcementLoadSeq += 1; usersLoadSeq += 1
        refreshTask?.cancel(); refreshTask = nil
        cancelRefreshAll()
        token = nil; sessionValidated = false
        validatingSession = false; sessionValidationError = nil
        clearCache(); clearInMemoryData()
        Keychain.delete("adminToken"); Keychain.delete("adminRefresh")
        UserDefaults.standard.removeObject(forKey: "adminToken")
        UserDefaults.standard.removeObject(forKey: "adminRefresh")
        errorText = message
    }

    /// v2.3.4：Storage 接口自带 401 处理，刷新被服务端明确拒绝时同样踢出并清缓存；
    /// 断网/500 刷新失败不踢（lastRefreshRejected 为 false）。返回是否已踢出。
    @discardableResult
    private func expireIfRefreshRejected() -> Bool {
        guard lastRefreshRejected else { return false }
        expireSession(message: "登录已过期，请重新登录。")
        return true
    }

    private func request(_ path: String, method: String = "GET",
                         body: [String: Any]? = nil,
                         auth: Bool = false, prefer: String? = nil, retried: Bool = false,
                         allowRefresh: Bool = true) async throws -> Data {
        var req = URLRequest(url: URL(string: base + path)!)
        req.timeoutInterval = 18
        req.httpMethod = method
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + (auth ? (token ?? anonKey) : anonKey),
                     forHTTPHeaderField: "Authorization")
        if let prefer { req.setValue(prefer, forHTTPHeaderField: "Prefer") }
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let sentToken = token
        let (data, resp) = try await URLSession.shared.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            if auth, allowRefresh, (resp as? HTTPURLResponse)?.statusCode == 401, token == sentToken {
                if !retried, await refreshSession() {
                    return try await request(path, method: method, body: body, auth: auth, prefer: prefer, retried: true)
                }
                // 刷新临时失败（断网/500）不销毁会话；只有刷新被服务端明确拒绝才清
                // v2.3.4：被踢时持久缓存+内存一起清（expireSession），不只清 token
                if lastRefreshRejected {
                    expireSession(message: "登录已过期，请重新登录。")
                } else {
                    errorText = "网络不稳，登录状态保留，下拉重试。"
                }
            }
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            // 错误归类中文，不把服务端响应正文抛给界面
            let msg: String
            switch code {
            case 401: msg = "登录已过期，请重新登录。"
            case 403: msg = "没有权限做这个操作。"
            case 404: msg = "要找的内容不存在。"
            case 429: msg = "操作太频繁，稍等再试。"
            case 500...599: msg = "服务器出错（\(code)），稍后重试。"
            default: msg = "请求失败（\(code)），稍后重试。"
            }
            throw NSError(domain: "KotiyaAdmin", code: code,
                          userInfo: [NSLocalizedDescriptionKey: msg])
        }
        return data
    }

    static func emailForName(_ name: String) -> String {
        let n = name.trimmingCharacters(in: .whitespaces).lowercased()
        if n.contains("@") { return n }
        if n.allSatisfy({ $0.isLetter || $0.isNumber }) && n.allSatisfy({ $0.isASCII }) { return n + "@kotiya.local" }
        let bytes = Array(n.utf8)
        let target: [UInt8]
        if bytes.count <= 28 {
            target = bytes
        } else {
            target = Array(SHA256.hash(data: Data(bytes)).prefix(28))
        }
        let hex = target.map { String(format: "%02x", $0) }.joined()
        return "u" + hex + "@kotiya.local"
    }
    func login(email rawEmail: String, password: String) async {
        let email = Self.emailForName(rawEmail)
        busy = true; errorText = nil
        defer { busy = false }
        sessionSeq += 1
        messageLoadSeq += 1; driveLoadSeq += 1
        announcementLoadSeq += 1; usersLoadSeq += 1
        refreshTask?.cancel(); refreshTask = nil
        cancelRefreshAll()
        clearCache()
        clearInMemoryData()
        token = nil; sessionValidated = false
        Keychain.delete("adminToken"); Keychain.delete("adminRefresh")
        do {
            let data = try await request("/auth/v1/token?grant_type=password",
                                         method: "POST",
                                         body: ["email": email, "password": password])
            struct Resp: Decodable { let access_token: String; let refresh_token: String? }
            let r = try JSONDecoder().decode(Resp.self, from: data)
            token = r.access_token
            sessionValidated = false
            do {
                _ = try await request("/rest/v1/rpc/admin_list_users", method: "POST", body: [:], auth: true, allowRefresh: false)
            } catch let e as URLError {
                token = nil; sessionValidated = false
                errorText = e.code == .notConnectedToInternet
                    ? "网络不可用，请检查后重试"
                    : "网络错误，请稍后重试"
                return
            } catch {
                token = nil; sessionValidated = false
                let code = (error as NSError).code
                errorText = code == 403 ? "该账号不是管理员"
                    : code == 401 ? "登录已失效，请重试"
                    : (500...599).contains(code) ? "服务器繁忙（\(code)），稍后重试"
                    : "登录校验失败（\(code)）"
                return
            }
            sessionValidated = true
            self.email = email
            if !Keychain.set(r.access_token, key: "adminToken") {
                settingsError = "登录状态保存失败，重开可能需重新登录"
            }
            if let rt = r.refresh_token { _ = Keychain.set(rt, key: "adminRefresh") }
            UserDefaults.standard.removeObject(forKey: "adminToken")
            UserDefaults.standard.removeObject(forKey: "adminRefresh")
            UserDefaults.standard.set(email, forKey: "adminEmail")
            await refreshAll()
        } catch let e as URLError {
            errorText = e.code == .notConnectedToInternet
                ? "网络不可用，请检查后重试"
                : "网络错误，请稍后重试"
        } catch {
            let code = (error as NSError).code
            errorText = (400...499).contains(code)
                ? "账号或密码不正确"
                : "服务器繁忙（\(code)），稍后重试"
        }
    }

    func validateStoredSession() async {
        guard let token, !sessionValidated, !validatingSession else { return }
        if !Self.tokenExpiredOrNear(token) { sessionValidated = true; return }
        validatingSession = true; sessionValidationError = nil
        defer { validatingSession = false }
        let seq = sessionSeq
        let refreshed = await refreshSession()
        guard seq == sessionSeq else { return }
        if !refreshed {
            if lastRefreshRejected {
                expireSession(message: "登录已过期，请重新登录")
            } else {
                sessionValidationError = "网络不稳，请重试"
            }
            return
        }
        guard self.token != nil else { return }
        do {
            let data = try await request("/rest/v1/rpc/admin_list_users", method: "POST",
                                         body: [:], auth: true, allowRefresh: false)
            guard seq == sessionSeq else { return }
            if let users = try? JSONDecoder().decode([AdminUser].self, from: data) {
                allUsers = users; usersLoaded = true; usersError = nil
            }
            sessionValidated = true
            await refreshAll()
        } catch let e as URLError {
            sessionValidationError = e.code == .timedOut
                ? "验证超时，请重试" : "网络不可用，请重试"
        } catch {
            let code = (error as NSError).code
            if code == 401 || code == 403 {
                logout()
                errorText = "登录已失效，请重新登录"
            } else {
                sessionValidationError = "验证失败，请重试"
            }
        }
    }

    func logout() {
        sessionSeq += 1
        // 作废全部在途加载，旧请求晚返回不把数据填回已退出状态
        messageLoadSeq += 1; driveLoadSeq += 1
        announcementLoadSeq += 1; usersLoadSeq += 1
        refreshTask?.cancel(); refreshTask = nil
        cancelRefreshAll()  // v2.3.4：登出立刻登入，旧刷新不吞首次刷新
        token = nil; sessionValidated = false
        validatingSession = false; sessionValidationError = nil
        clearCache()  // 缓存含留言/用户/文件名，退出即删不残留
        clearInMemoryData()
        errorText = nil
        Keychain.delete("adminToken")
        Keychain.delete("adminRefresh")
        // 普通账号自动登录与待跳转状态一并清，预览数据不残留
        Keychain.delete("siteAccountPass")
        UserDefaults.standard.removeObject(forKey: "siteAccountName")
        UserDefaults.standard.removeObject(forKey: "pendingShortcut")
        UserDefaults.standard.removeObject(forKey: "pendingPreview")
        UserDefaults.standard.removeObject(forKey: "adminToken")
        UserDefaults.standard.removeObject(forKey: "adminRefresh")
        WKWebsiteDataStore.default().removeData(
            ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(),
            modifiedSince: .distantPast) {}
    }

    private var refreshTask: Task<Bool, Never>?
    private var refreshGeneration = 0
    private var lastRefreshRejected = false
    /// 用 refresh token 续期（单飞：并发调用共用同一次刷新，避免轮换后旧 token 互踢）。
    func refreshSession() async -> Bool {
        if let t = refreshTask { return await t.value }
        refreshGeneration += 1
        let gen = refreshGeneration
        let t = Task { await self.performRefresh() }
        refreshTask = t
        let ok = await t.value
        if refreshGeneration == gen { refreshTask = nil }  // 只有创建者能清引用
        return ok
    }
    private func performRefresh() async -> Bool {
        // v2.2.1：refresh token 从 Keychain 读，旧 UserDefaults 明文自动迁移清除
        var storedRefresh = Keychain.get("adminRefresh")
        if storedRefresh == nil, let old = UserDefaults.standard.string(forKey: "adminRefresh") {
            if Keychain.set(old, key: "adminRefresh") {
                UserDefaults.standard.removeObject(forKey: "adminRefresh")
            }
            storedRefresh = old
        }
        guard let rt = storedRefresh else { lastRefreshRejected = true; return false }
        let seq = sessionSeq
        var req = URLRequest(url: URL(string: base + "/auth/v1/token?grant_type=refresh_token")!)
        req.timeoutInterval = 15
        req.httpMethod = "POST"
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try? JSONSerialization.data(withJSONObject: ["refresh_token": rt])
        guard let (data, resp) = try? await URLSession.shared.data(for: req) else {
            lastRefreshRejected = false; return false  // 断网：保留会话
        }
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard code == 200 else {
            lastRefreshRejected = (400...499).contains(code)  // 4xx=refresh token 真失效
            return false
        }
        struct Resp: Decodable { let access_token: String; let refresh_token: String? }
        guard let r = try? JSONDecoder().decode(Resp.self, from: data) else {
            lastRefreshRejected = false; return false
        }
        guard seq == sessionSeq else { return false }  // 已退出/换号，旧刷新不复活
        lastRefreshRejected = false
        token = r.access_token
        _ = Keychain.set(r.access_token, key: "adminToken")
        if let nrt = r.refresh_token { _ = Keychain.set(nrt, key: "adminRefresh") }
        return true
    }

    @Published var notifyStatus: String = "未开启"
    func refreshNotifyStatus() async {
        let s = await UNUserNotificationCenter.current().notificationSettings()
        switch s.authorizationStatus {
        case .authorized, .provisional, .ephemeral: notifyStatus = "已开启"
        case .denied: notifyStatus = "已拒绝（去系统设置开）"
        default: notifyStatus = "未开启"
        }
    }
    func requestNotify() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            Task { @MainActor in
                // 刚授权先把基准同步到当前最新，不补报旧留言
                if granted, let latest = self.messages.map(\.id).max(), latest > 0 {
                    UserDefaults.standard.set(latest, forKey: "lastMsgId")
                }
                await self.refreshNotifyStatus()
            }
        }
    }
    func notifyNewMessages() {
        // 按最新留言 id 判断（删旧来新条数不变也不漏报；超上限也不失效）
        let latestId = messages.map(\.id).max() ?? 0
        let lastId = UserDefaults.standard.integer(forKey: "lastMsgId")
        if lastId > 0, latestId > lastId, notifyStatus == "已开启" {
            let c = UNMutableNotificationContent()
            c.title = "kotiya 有新留言"
            c.body = messages.first.map { "\($0.name)：\($0.text)" } ?? ""
            c.sound = .default
            UNUserNotificationCenter.current().add(
                UNNotificationRequest(identifier: UUID().uuidString, content: c, trigger: nil))
        }
        // 无论是否授权都推进基准，之后授权不补报旧留言
        if latestId > 0 {
            UserDefaults.standard.set(latestId, forKey: "lastMsgId")
        }
    }
    private var refreshAllTask: Task<Void, Never>?
    private var refreshAllGeneration = 0
    private var refreshAllSessionSeq: Int?  // 在途刷新属于哪个会话代次
    /// 作废在途 refreshAll（登出/换号/被踢）：代次+1 防旧任务完成时误清新任务引用。
    private func cancelRefreshAll() {
        refreshAllGeneration += 1
        refreshAllTask?.cancel(); refreshAllTask = nil
        refreshAllSessionSeq = nil
    }
    /// v2.3.3：合并并发调用而不是直接丢弃——旧版去重 return + 视图 .task
    /// 随页面切换被取消，首次加载被误杀，进页没东西要手动下拉。
    /// 现在跑在独立 Task 里（不随视图取消），后来者等同一次完成。
    /// v2.3.4：只合并同一会话代次的刷新；登出立刻登入时旧会话在途刷新
    /// 不再吞掉新账号首次刷新——取消旧的、立刻跑新的。
    func refreshAll() async {
        let sSeq = sessionSeq
        if let t = refreshAllTask, refreshAllSessionSeq == sSeq { await t.value; return }
        refreshAllTask?.cancel()  // 旧会话残留刷新，作废不等待
        refreshAllGeneration += 1
        let gen = refreshAllGeneration
        let t = Task { await self.performRefreshAll(sessionSeq: sSeq) }
        refreshAllTask = t
        refreshAllSessionSeq = sSeq
        await t.value
        if refreshAllGeneration == gen { refreshAllTask = nil; refreshAllSessionSeq = nil }
    }
    private func performRefreshAll(sessionSeq sSeq: Int) async {
        guard sSeq == sessionSeq else { return }
        await refreshNotifyStatus()
        guard sSeq == sessionSeq else { return }
        if let token, Self.tokenExpiredOrNear(token) { _ = await refreshSession() }
        guard sSeq == sessionSeq else { return }
        await withTaskGroup(of: Void.self) { group in
            group.addTask { await self.loadMessages() }
            group.addTask { await self.loadAnnouncement() }
            group.addTask { await self.loadDrive() }
            group.addTask { await self.loadGate() }
            group.addTask { await self.loadAllUsers() }
        }
        // 旧会话刷新晚完成不把空/旧数据写回新账号缓存
        guard sSeq == sessionSeq else { return }
        saveCache()
    }

    func loadDrive() async {
        driveLoadSeq += 1
        let seq = driveLoadSeq
        let sSeq = sessionSeq
        driveLoading = true
        defer { if seq == driveLoadSeq { driveLoading = false } }
        do {
            let all = try await listStorageRecursive(bucket: "drive", prefix: "", skipTrash: true)
            guard seq == driveLoadSeq, sSeq == sessionSeq else { return }
            driveFiles = all.filter {
                !$0.name.hasPrefix("trash/")
                    && !$0.name.hasPrefix("anki/") && !$0.name.contains("/anki/")
                    && ($0.name as NSString).lastPathComponent != ".emptyFolderPlaceholder"
            }
            ankiFiles = all.filter { $0.name.hasPrefix("anki/") || $0.name.contains("/anki/") }
            driveLoaded = true; driveError = nil; saveCache()
        } catch {
            guard seq == driveLoadSeq, sSeq == sessionSeq else { return }
            if !driveLoaded { driveError = "网盘加载失败，下拉重试" }
        }
        do {
            let avatars = try await listStorageRecursive(bucket: "assets", prefix: "avatars/")
            if seq == driveLoadSeq, sSeq == sessionSeq { avatarFiles = avatars }
        } catch {
            if seq == driveLoadSeq, sSeq == sessionSeq, driveError == nil, avatarFiles.isEmpty {
                driveError = "头像加载失败，下拉重试"
            }
        }
        await loadPageVersion()
    }

    private func listStorage(bucket: String, prefix: String) async throws -> [DriveFile] {
        guard let url = URL(string: base + "/storage/v1/object/list/" + bucket) else {
            throw NSError(domain: "KotiyaAdmin", code: -1,
                          userInfo: [NSLocalizedDescriptionKey: "列表地址无效"])
        }
        let sSeq = sessionSeq
        var req = URLRequest(url: url)
        req.timeoutInterval = 18
        req.httpMethod = "POST"
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        let sentToken = token
        req.setValue("Bearer " + (sentToken ?? anonKey), forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        var all: [DriveFile] = []
        var offset = 0
        while true {
            req.httpBody = try JSONSerialization.data(withJSONObject:
                ["prefix": prefix, "limit": 1000, "offset": offset,
                 "sortBy": ["column": "name", "order": "asc"]])
            var (data, resp) = try await URLSession.shared.data(for: req)
            if (resp as? HTTPURLResponse)?.statusCode == 401,
               sSeq == sessionSeq, token == sentToken,
               await refreshSession() {
                guard sSeq == sessionSeq else {
                    throw NSError(domain: "KotiyaAdmin", code: 401, userInfo: [NSLocalizedDescriptionKey: "登录已过期"])
                }
                req.setValue("Bearer " + (token ?? anonKey), forHTTPHeaderField: "Authorization")
                (data, resp) = try await URLSession.shared.data(for: req)
            }
            guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if code == 401, sSeq == sessionSeq, token == sentToken { expireIfRefreshRejected() }
                throw NSError(domain: "KotiyaAdmin", code: code,
                              userInfo: [NSLocalizedDescriptionKey: "HTTP \(code)"])
            }
            let page = try JSONDecoder().decode([DriveFile].self, from: data)
            all += page
            if page.count < 1000 { break }
            offset += page.count
        }
        return all
    }

    private func listStorageRecursive(bucket: String, prefix: String, depth: Int = 0, skipTrash: Bool = false) async throws -> [DriveFile] {
        let entries = try await listStorage(bucket: bucket, prefix: prefix)
        var out: [DriveFile] = []
        for e in entries {
            if e.fileId != nil {
                out.append(DriveFile(name: prefix + e.name, fileId: e.fileId, metadata: e.metadata))
            } else if depth < 4 {
                let nextPrefix = prefix + e.name + "/"
                if skipTrash && (e.name == "trash" || nextPrefix.contains("/trash/")) { continue }
                out += try await listStorageRecursive(bucket: bucket, prefix: nextPrefix, depth: depth + 1, skipTrash: skipTrash)
            }
        }
        return out
    }

    private func loadPageVersion() async {
        guard let url = URL(string: "https://kotiya.kz.ci/?v=\(Int(Date().timeIntervalSince1970))") else { return }
        var req = URLRequest(url: url); req.timeoutInterval = 15
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let html = String(data: data, encoding: .utf8),
              let r = html.range(of: "kotiya-page\" content=\"") else { return }
        pageVersion = String(html[r.upperBound...].prefix(while: { $0 != "\"" }))
    }

    func loadGate() async {
        let sSeq = sessionSeq
        do {
            let data = try await request("/rest/v1/site_config?select=value&key=eq.gate_enabled", auth: true)
            guard sSeq == sessionSeq else { return }
            struct Row: Decodable { let value: String }
            gateEnabled = try JSONDecoder().decode([Row].self, from: data).first?.value != "0"
            gateLoadedValue = gateEnabled
            gateLoaded = true; settingsError = nil
        } catch {
            if sSeq == sessionSeq, !gateLoaded { settingsError = "开屏状态加载失败，下拉重试" }
        }
    }
    private var gateSaving = false
    private var gateRollbackValue: Bool?
    func saveGate(_ value: Bool? = nil) async {
        let target = value ?? gateEnabled
        if gateRollbackValue == target { gateRollbackValue = nil; return }
        if gateLoadedValue == target { return }
        if gateSaving { return }
        let sSeq = sessionSeq
        gateSaving = true
        defer { gateSaving = false }
        while sSeq == sessionSeq, gateLoadedValue != gateEnabled {
            let sent = gateEnabled
            do {
                _ = try await request("/rest/v1/site_config", method: "POST",
                                      body: ["key": "gate_enabled", "value": sent ? "1" : "0"],
                                      auth: true, prefer: "resolution=merge-duplicates")
                guard sSeq == sessionSeq else { return }
                gateLoadedValue = sent; gateLoaded = true; settingsError = nil
            } catch {
                guard sSeq == sessionSeq else { return }
                settingsError = "保存失败，已恢复"
                let rollback = gateLoadedValue ?? !sent
                gateRollbackValue = rollback
                gateEnabled = rollback
                return
            }
        }
    }

    /// 删除网盘文件（与安卓/网页对齐）：普通文件先移进回收站
    /// trash/<时间戳>__<原路径>，真删只在回收站清理时发生；
    /// 受保护文件（gate/anki/avatars）直接拦截，只看不删。
    @discardableResult
    func deleteDriveFile(_ f: DriveFile) async -> Bool {
        if f.isProtected && !f.isTrash {
            driveError = "受保护文件不能删除（学习同步包/头像/gate 视频只看不删）。"
            return false
        }
        do {
            let ok: Bool
            if f.isTrash {
                ok = try await storageRequest(
                    path: "/storage/v1/object/drive", method: "DELETE",
                    body: ["prefixes": [f.name]])
            } else {
                let stamp = Int64(Date().timeIntervalSince1970 * 1000)
                let destination = "trash/\(stamp)__"
                    + f.name.replacingOccurrences(of: "/", with: "__")
                ok = try await storageRequest(
                    path: "/storage/v1/object/move", method: "POST",
                    body: ["bucketId": "drive", "sourceKey": f.name,
                           "destinationKey": destination])
            }
            guard ok else {
                driveError = f.isTrash ? "回收站清理失败，登录可能过期。"
                    : "移到回收站失败，登录可能过期。"
                return false
            }
            driveLoadSeq += 1  // 作废在途列表，防已删文件复活
            driveFiles.removeAll { $0.name == f.name }
            ankiFiles.removeAll { $0.name == f.name }
            avatarFiles.removeAll { $0.name == f.name }
            return true
        } catch {
            driveError = f.isTrash ? "回收站清理失败。" : "移到回收站失败。"
            return false
        }
    }

    /// Storage 接口统一请求：带 token，401 刷新后重试一次；
    /// 刷新被明确拒绝时踢出会话。返回是否 2xx。
    private func storageRequest(path: String, method: String,
                                body: [String: Any]) async throws -> Bool {
        guard let url = URL(string: base + path) else { return false }
        let sSeq = sessionSeq
        let sentToken = token
        var req = URLRequest(url: url)
        req.timeoutInterval = 18
        req.httpMethod = method
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + (sentToken ?? anonKey), forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        var (_, resp) = try await URLSession.shared.data(for: req)
        if (resp as? HTTPURLResponse)?.statusCode == 401,
           sSeq == sessionSeq, token == sentToken,
           await refreshSession() {
            guard sSeq == sessionSeq else { return false }
            req.setValue("Bearer " + (token ?? anonKey), forHTTPHeaderField: "Authorization")
            (_, resp) = try await URLSession.shared.data(for: req)
        }
        if (resp as? HTTPURLResponse)?.statusCode == 401, sSeq == sessionSeq, token == sentToken {
            _ = expireIfRefreshRejected()
        }
        guard let http = resp as? HTTPURLResponse else { return false }
        return (200..<300).contains(http.statusCode)
    }

    func loadMessages() async {
        messageLoadSeq += 1
        let seq = messageLoadSeq
        let sSeq = sessionSeq
        messagesLoading = true
        defer { if seq == messageLoadSeq { messagesLoading = false } }
        do {
            let data = try await request(
                "/rest/v1/guestbook?select=id,name,text,created_at&order=created_at.desc&limit=1000")
            let loaded = try JSONDecoder().decode([GuestMessage].self, from: data)
            guard seq == messageLoadSeq, sSeq == sessionSeq else { return }
            messages = loaded
            let total = await fetchMessageTotal()
            guard seq == messageLoadSeq, sSeq == sessionSeq else { return }
            messageTotal = total ?? messages.count
            messagesLoaded = true; messagesError = nil; saveCache()
            await refreshNotifyStatus()
            notifyNewMessages()
        } catch {
            // v2.3.4：已有留言时重复加载失败不误报、不清空
            if seq == messageLoadSeq, sSeq == sessionSeq, !messagesLoaded {
                messagesError = "留言加载失败，下拉重试。"
            }
        }
    }

    /// 真实留言总数（Content-Range），拿不到返回 nil 用已加载条数兜底。
    private func fetchMessageTotal() async -> Int? {
        guard let url = URL(string: base + "/rest/v1/guestbook?select=id") else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 15
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + anonKey, forHTTPHeaderField: "Authorization")
        req.setValue("count=exact", forHTTPHeaderField: "Prefer")
        req.setValue("0-0", forHTTPHeaderField: "Range")
        guard let (_, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              let range = http.value(forHTTPHeaderField: "Content-Range"),
              let total = range.split(separator: "/").last, let n = Int(total) else { return nil }
        return n
    }

    func deleteMessage(_ m: GuestMessage, reload: Bool = true) async {
        do {
            _ = try await request("/rest/v1/guestbook?id=eq.\(m.id)",
                                  method: "DELETE", auth: true)
            messageLoadSeq += 1  // 作废在途加载，防已删留言复活
            messages.removeAll { $0.id == m.id }
            if reload { await loadMessages() }  // 总数以服务端为准，不手动扣（防少算）
        } catch {
            messagesError = "删除失败，登录可能过期，请重新登录。"
        }
    }

    func loadAnnouncement() async {
        announcementLoadSeq += 1
        let seq = announcementLoadSeq
        let sSeq = sessionSeq
        announcementLoading = true
        defer { if seq == announcementLoadSeq { announcementLoading = false } }
        do {
            let data = try await request(
                "/rest/v1/site_config?select=value&key=eq.announcement")
            struct Row: Decodable { let value: String }
            let rows = try JSONDecoder().decode([Row].self, from: data)
            guard seq == announcementLoadSeq, sSeq == sessionSeq else { return }
            announcement = rows.first?.value ?? ""
            announcementLoaded = true; announcementError = nil; saveCache()
        } catch {
            // 已加载成功过则重复失败不误报；从没成功仍提示（防覆盖发布）
            if seq == announcementLoadSeq, sSeq == sessionSeq, !announcementLoaded {
                announcementError = "公告加载失败，先下拉刷新，加载成功前不能发布。"
            }
        }
    }

    func publishAnnouncement() async -> Bool {
        guard announcementLoaded else {
            announcementError = "公告还没加载成功，不能发布，先下拉刷新。"
            return false
        }
        announcementLoadSeq += 1  // 作废在途加载，防旧公告覆盖刚发布内容
        busy = true; defer { busy = false }
        do {
            _ = try await request("/rest/v1/site_config", method: "POST",
                                  body: ["key": "announcement",
                                         "value": announcement.trimmingCharacters(in: .whitespaces)],
                                  auth: true, prefer: "resolution=merge-duplicates")
            announcementError = nil
            return true
        } catch {
            announcementError = "公告发布失败，登录可能过期，请重新登录。"
            return false
        }
    }
}


extension AdminStore {
    func loadAllUsers() async {
        usersLoadSeq += 1
        let seq = usersLoadSeq
        let sSeq = sessionSeq
        usersLoading = true
        defer { if seq == usersLoadSeq { usersLoading = false } }
        do {
            let data = try await request("/rest/v1/rpc/admin_list_users", method: "POST", body: [:], auth: true)
            let loaded = try JSONDecoder().decode([AdminUser].self, from: data)
            guard seq == usersLoadSeq, sSeq == sessionSeq else { return }
            allUsers = loaded
            usersError = nil; usersLoaded = true; saveCache()
        } catch {
            if seq == usersLoadSeq, sSeq == sessionSeq {
                if (error as NSError).code == 403 {
                    // 后台刷新发现已被降权：踢回登录，不留假后台
                    logout()
                    errorText = "账号已被降权或登录失效，请重新登录。"
                } else if !usersLoaded {
                    // 已有用户数据时重复加载失败不误报、不清空
                    usersError = "全部用户加载失败，下拉重试。"
                }
            }
        }
    }
    func setPermission(account: String, perm: String, enabled: Bool) async -> Bool {
        do {
            _ = try await request("/rest/v1/rpc/admin_set_user_permission", method: "POST",
                body: ["target_account": account, "perm": perm, "enabled": enabled], auth: true)
            await loadAllUsers(); return true  // 重拉失败时详情页本地状态仍是刚保存值
        } catch { return false }
    }
    func requireReverify(name: String) async -> Bool {
        do {
            let data = try await request("/rest/v1/site_config?select=value&key=eq.study_reverify", auth: true)
            struct Row: Decodable { let value: String }
            let rows = try JSONDecoder().decode([Row].self, from: data)
            var map: [String: Double] = [:]
            if let first = rows.first, !first.value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                guard let parsed = try JSONSerialization.jsonObject(with: Data(first.value.utf8)) as? [String: Double] else {
                    return false
                }
                map = parsed
            }
            map[name.lowercased()] = Date().timeIntervalSince1970 * 1000
            let json = String(data: try JSONSerialization.data(withJSONObject: map), encoding: .utf8) ?? "{}"
            _ = try await request("/rest/v1/site_config", method: "POST",
                body: ["key": "study_reverify", "value": json], auth: true,
                prefer: "resolution=merge-duplicates")
            return true
        } catch { return false }
    }
}


struct ScheduledAnnouncement: Identifiable, Decodable {
    let id: Int; let text: String; let publish_at: String; let status: String?
}
struct AuditEntry: Identifiable, Decodable {
    let id: Int; let created_at: String; let actor: String; let action: String; let target: String; let detail: String
    private static let isoFrac: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()
    private static let isoPlain = ISO8601DateFormatter()
    private static let outFmt: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f
    }()
    var dateText: String {
        guard let d = Self.isoFrac.date(from: created_at) ?? Self.isoPlain.date(from: created_at) else {
            return created_at
        }
        return Self.outFmt.string(from: d)
    }
}
extension AdminStore {
    func loadAudit() async -> [AuditEntry]? {
        do {
            let data = try await request("/rest/v1/admin_audit_log?select=*&order=created_at.desc&limit=100", auth: true)
            return try JSONDecoder().decode([AuditEntry].self, from: data)
        } catch { return nil }
    }
    func scheduleAnnouncement(text: String, at date: Date) async -> Bool {
        let iso = ISO8601DateFormatter().string(from: date)
        let trimmed = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(200))
        return (try? await request("/rest/v1/scheduled_announcements", method: "POST",
            body: ["text": trimmed, "publish_at": iso, "status": "pending"], auth: true)) != nil
    }
    func loadScheduledAnnouncements() async -> [ScheduledAnnouncement]? {
        do {
            let data = try await request(
                "/rest/v1/scheduled_announcements?select=id,text,publish_at,status&status=eq.pending&order=publish_at.asc&limit=50",
                auth: true)
            return try JSONDecoder().decode([ScheduledAnnouncement].self, from: data)
        } catch { return nil }
    }
    func cancelScheduledAnnouncement(id: Int) async -> Bool {
        guard let data = try? await request("/rest/v1/scheduled_announcements?id=eq.\(id)&status=eq.pending",
            method: "PATCH", body: ["status": "cancelled"], auth: true, prefer: "return=representation"),
              let rows = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return false
        }
        return !rows.isEmpty
    }
    /// 返回没删掉的 id（界面保留选中并报错，不假装全删）。
    func deleteMessages(ids: [Int]) async -> [Int] {
        var failed: [Int] = []
        for id in ids {
            guard let m = messages.first(where: { $0.id == id }) else {
                failed.append(id); continue  // 找不到也算失败，不假装全删
            }
            await deleteMessage(m, reload: false)
            if messages.contains(where: { $0.id == id }) { failed.append(id) }
        }
        await loadMessages()
        if !failed.isEmpty { messagesError = "批量删有 \(failed.count) 条没删掉，已保留选中。" }
        return failed
    }
    private func csvField(_ v: String) -> String {
        var s = v
        // 防 Excel 公式注入（前导空格/Tab 也算）
        let trimmed = s.drop(while: { $0 == " " || $0 == "\t" })
        if let first = trimmed.first, "=+@-\t\r".contains(first) { s = "'" + s }
        return "\"" + s.replacingOccurrences(of: "\"", with: "\"\"") + "\""
    }
    func exportCSV() -> String {
        var out = "type,name,text,created_at\n"
        for m in messages {
            out += [csvField("message"), csvField(m.name), csvField(m.text), csvField(m.created_at)].joined(separator: ",") + "\n"
        }
        for u in allUsers {
            out += [csvField("user"), csvField(u.name), csvField(u.account ?? ""), csvField(u.created_at ?? "")].joined(separator: ",") + "\n"
        }
        return out
    }
    /// 真 .csv 文件分享（带 BOM，Excel 打开中文不乱码）。
    func makeCSVFile() -> URL? {
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("kotiya导出.csv")
        do {
            try ("\u{FEFF}" + exportCSV()).write(to: url, atomically: true, encoding: .utf8)
            return url
        } catch { settingsError = "CSV 生成失败。"; return nil }
    }
}

extension AdminStore {
    struct UserFiles {
        var drive: [DriveFile] = []        // 他的网盘文件 <uid>/files/
        var ankiSync: [DriveFile] = []     // 学习同步包（非媒体）
        var ankiMedia: [DriveFile] = []    // 学习媒体（只汇总展示）
        var avatars: [DriveFile] = []
        var matchedBy: String?             // 匹配依据：uid / 账号名 / 显示名
        var isEmpty: Bool { drive.isEmpty && ankiSync.isEmpty && ankiMedia.isEmpty && avatars.isEmpty }
    }
    /// 按用户单独归类：优先 uid 路径段，其次账号名/显示名路径段或旧版 name. 前缀。
    func filesForUser(_ u: AdminUser) -> UserFiles {
        var out = UserFiles()
        let uidKeys = u.uidCandidates.map { $0.lowercased() }
        let nameKeys = [u.account, u.display_name].compactMap { $0 }
            .map { $0.lowercased() }.filter { !$0.isEmpty }
        func belongs(_ f: DriveFile, keys: [String]) -> Bool {
            let parts = f.name.lowercased().split(separator: "/").map(String.init)
            if parts.contains(where: { keys.contains($0) }) { return true }
            let base = (f.name as NSString).lastPathComponent.lowercased()
            return keys.contains { base.hasPrefix($0 + ".") }
        }
        for keys in [uidKeys, nameKeys] where !keys.isEmpty {
            let d = driveFiles.filter { belongs($0, keys: keys) }
            let a = ankiFiles.filter { belongs($0, keys: keys) }
            if !d.isEmpty || !a.isEmpty {
                out.drive = d
                out.ankiMedia = a.filter { $0.name.contains("/media/") || $0.name.hasPrefix("media/") }
                out.ankiSync = a.filter { !out.ankiMedia.contains($0) }
                out.matchedBy = keys == uidKeys ? "uid" : "账号名/显示名"
                break
            }
        }
        let avatarNames = Set(nameKeys.map { $0 + ".jpg" } + uidKeys.map { $0 + ".jpg" })
        out.avatars = avatarFiles.filter {
            avatarNames.contains(($0.name as NSString).lastPathComponent.lowercased())
        }
        if out.matchedBy == nil && !out.avatars.isEmpty { out.matchedBy = "账号名/显示名" }
        return out
    }
}

extension AdminStore {
    func deleteUser(account: String) async -> Bool {
        let ok = (try? await request("/rest/v1/rpc/admin_delete_user", method: "POST",
            body: ["target_account": account], auth: true)) != nil
        if ok {
            usersLoadSeq += 1  // 作废在途列表
            allUsers.removeAll { $0.account == account }  // 本地先移除，重拉失败也不留已删用户
        }
        return ok
    }
}

extension AdminStore {
    /// drive 私有化：签名 URL（兼容旧路径与 <user_id>/files/...）
    func signedURL(path: String) async -> URL? {
        // 逐段编码（中文/空格/#/? 文件名不再强解包闪退）
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        let encoded = path.split(separator: "/")
            .map { String($0).addingPercentEncoding(withAllowedCharacters: allowed) ?? String($0) }
            .joined(separator: "/")
        guard let url = URL(string: base + "/storage/v1/object/sign/drive/" + encoded) else {
            driveError = "预览打不开：文件路径无效。"
            return nil
        }
        let sSeq = sessionSeq
        let sentToken = token
        var req = URLRequest(url: url)
        req.timeoutInterval = 18
        req.httpMethod = "POST"
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + (sentToken ?? anonKey), forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try? JSONSerialization.data(withJSONObject: ["expiresIn": 3600])
        var signedData = try? await URLSession.shared.data(for: req)
        if (signedData?.1 as? HTTPURLResponse)?.statusCode == 401,
           sSeq == sessionSeq, token == sentToken,
           await refreshSession() {
            guard sSeq == sessionSeq else { return nil }
            req.setValue("Bearer " + (token ?? anonKey), forHTTPHeaderField: "Authorization")
            signedData = try? await URLSession.shared.data(for: req)
        }
        guard let (data, resp) = signedData else {
            driveError = "网络不可用，请重试"; return nil
        }
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let signed = obj["signedURL"] as? String else {
            if code == 401, sSeq == sessionSeq, token == sentToken, expireIfRefreshRejected() { return nil }
            driveError = code == 401 ? "登录已过期"
                : code == 403 ? "无权限预览"
                : code == 404 ? "文件不存在"
                : "预览失败（\(code)）"
            return nil
        }
        driveError = nil
        return URL(string: base + "/storage/v1" + signed)
    }
    func loadTrash() async -> [DriveFile]? {
        do { return try await listStorageRecursive(bucket: "drive", prefix: "trash/") }
        catch { return nil }
    }
    func clearTrash() async -> [DriveFile]? {
        guard let files = await loadTrash() else { return nil }
        if !files.isEmpty {
            let names = files.map(\.name)
            _ = try? await storageRequest(
                path: "/storage/v1/object/drive", method: "DELETE",
                body: ["prefixes": names])
        }
        guard let remaining = await loadTrash() else { return nil }
        if !remaining.isEmpty { settingsError = "还有 \(remaining.count) 个文件未清除" }
        return remaining
    }
}


enum Keychain {
    private static let service = "ci.kz.kotiya.admin"
    @discardableResult
    static func set(_ value: String, key: String) -> Bool {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                kSecAttrService as String: service,
                                kSecAttrAccount as String: key]
        let attrs: [String: Any] = [
            kSecValueData as String: Data(value.utf8),
            kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly]
        let updated = SecItemUpdate(q as CFDictionary, attrs as CFDictionary)
        if updated == errSecSuccess { return true }
        guard updated == errSecItemNotFound else { return false }
        var add = q
        for (k, v) in attrs { add[k] = v }
        return SecItemAdd(add as CFDictionary, nil) == errSecSuccess
    }
    static func get(_ key: String) -> String? {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                kSecAttrService as String: service,
                                kSecAttrAccount as String: key,
                                kSecReturnData as String: true]
        var out: AnyObject?
        if SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess,
           let data = out as? Data {
            return String(data: data, encoding: .utf8)
        }
        // 兼容迁移无 service 旧项
        let legacyQ: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                      kSecAttrAccount as String: key,
                                      kSecReturnData as String: true]
        var legacyOut: AnyObject?
        guard SecItemCopyMatching(legacyQ as CFDictionary, &legacyOut) == errSecSuccess,
              let data = legacyOut as? Data,
              let str = String(data: data, encoding: .utf8) else { return nil }
        if set(str, key: key) {
            SecItemDelete([kSecClass as String: kSecClassGenericPassword,
                           kSecAttrAccount as String: key] as CFDictionary)
        }
        return str
    }
    static func delete(_ key: String) {
        SecItemDelete([kSecClass as String: kSecClassGenericPassword,
                       kSecAttrService as String: service,
                       kSecAttrAccount as String: key] as CFDictionary)
        SecItemDelete([kSecClass as String: kSecClassGenericPassword,
                       kSecAttrAccount as String: key] as CFDictionary)
    }
}
