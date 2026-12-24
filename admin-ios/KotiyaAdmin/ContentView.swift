import SwiftUI
import SafariServices
import WebKit

struct ContentView: View {
    @EnvironmentObject var store: AdminStore
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var tab = 0
    @State private var launching = true
    @State private var windowWidth: CGFloat = 0
    /// v2.3.0 平板适配：regular width（iPad/横屏大窗）侧栏+详情双栏，
    /// compact（iPhone）保持底部 Tab。两边共用同一个 tab 状态，旋转不丢页。
    private let sections: [(tag: Int, title: String, icon: String)] = [
        (0, "留言", "text.bubble"), (1, "公告", "megaphone"),
        (2, "网盘", "externaldrive"), (5, "用户", "person.2"),
        (3, "设置", "gearshape"),
    ]
    @ViewBuilder private func sectionView(_ tag: Int) -> some View {
        switch tag {
        case 1: AnnouncementView()
        case 2: DriveView()
        case 5: UsersView()
        case 3: SettingsView()
        default: MessagesView()
        }
    }
    private var splitView: some View {
        NavigationSplitView {
            List(selection: Binding<Int?>(get: { tab }, set: { if let v = $0 { tab = v } })) {
                Section("kotiya 管理后台") {
                    ForEach(sections, id: \.tag) { s in
                        Label(s.title, systemImage: s.icon).tag(s.tag)
                    }
                }
                Section("站点状态") {
                    Group {
                        LabeledContent("留言总数", value: "\(store.messageTotal)")
                        LabeledContent("注册用户", value: "\(store.allUsers.count)")
                        LabeledContent("网盘文件", value: "\(store.driveFiles.count)")
                        LabeledContent("页面版本", value: store.pageVersion)
                    }
                    .selectionDisabled()
                }
            }
            .navigationTitle("kotiya 管理")
            .navigationSplitViewColumnWidth(min: 240, ideal: 280, max: 340)
        } detail: {
            sectionView(tab)
        }
        .navigationSplitViewStyle(.balanced)
    }
    var body: some View {
        Group {
        if store.token != nil && !store.sessionValidated {
            // 冷启动复验管理员中，不闪登录页、不进后台
            VStack(spacing: 16) {
                if store.validatingSession { ProgressView() }
                Text(store.sessionValidationError ?? "正在验证登录…")
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                if store.sessionValidationError != nil {
                    Button("重试验证") { Task { await store.validateStoredSession() } }
                        .buttonStyle(.borderedProminent)
                    Button("退出登录", role: .destructive) { store.logout() }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding(24)
            .task { await store.validateStoredSession() }
        } else if store.isLoggedIn {
            Group {
            // 大屏 iPhone 横屏虽是 regular，宽度 <700 仍用底部 Tab 不挤压
            if sizeClass == .regular && windowWidth >= 700 {
                splitView
            } else {
            TabView(selection: $tab) {
                MessagesView()
                    .modifier(TabIn(active: tab == 0))
                    .tabItem { Label("留言", systemImage: "text.bubble") }.tag(0)
                AnnouncementView()
                    .modifier(TabIn(active: tab == 1))
                    .tabItem { Label("公告", systemImage: "megaphone") }.tag(1)
                DriveView()
                    .modifier(TabIn(active: tab == 2))
                    .tabItem { Label("网盘", systemImage: "externaldrive") }.tag(2)
                UsersView()
                    .modifier(TabIn(active: tab == 5))
                    .tabItem { Label("用户", systemImage: "person.2") }.tag(5)
                SettingsView()
                    .modifier(TabIn(active: tab == 3))
                    .tabItem { Label("设置", systemImage: "gearshape") }.tag(3)
            }
            }
            }
            .tint(Color(red: 0.85, green: 0.25, blue: 0.30))
            .task { await store.refreshAll() }
            // v2.2.1 前台实时：每 30 秒拉一次留言，新留言走本地通知
            // （真 APNs 推送需要服务器证书，未做，不假装）
            .task {
                while !Task.isCancelled {
                    try? await Task.sleep(nanoseconds: 30_000_000_000)
                    if store.isLoggedIn { await store.loadMessages() }
                }
            }
            // v2.2.1 快捷方式跳转：长按图标「留言/网盘/在线预览」真跳对应页
            .onAppear { applyShortcut() }
            .onReceive(NotificationCenter.default.publisher(for: .kotiyaShortcut)) { _ in
                applyShortcut()
            }
            .transition(.opacity.combined(with: .scale(scale: 0.97)))
        } else {
            LoginView()
                .transition(.opacity.combined(with: .move(edge: .bottom)))
        }
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { windowWidth = $0 }
        .animation(.spring(response: 0.5, dampingFraction: 0.85), value: store.isLoggedIn)
        // applyShortcut 定义见文件末尾 extension
        .overlay {
            if launching {
                LaunchOverlay { launching = false }
                    .transition(.opacity)
            }
        }
    }

    private func applyShortcut() {
        guard let type = UserDefaults.standard.string(forKey: "pendingShortcut") else { return }
        UserDefaults.standard.removeObject(forKey: "pendingShortcut")
        switch type {
        case "messages": tab = 0
        case "drive": tab = 2
        case "preview":
            tab = 3
            UserDefaults.standard.set(true, forKey: "pendingPreview")
            NotificationCenter.default.post(name: .kotiyaOpenPreview, object: nil)
        default: break
        }
    }
}

extension Notification.Name {
    static let kotiyaShortcut = Notification.Name("kotiyaShortcut")
    static let kotiyaOpenPreview = Notification.Name("kotiyaOpenPreview")
}

struct LoginView: View {
    @EnvironmentObject var store: AdminStore
    @State private var email = ""
    @State private var password = ""
    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 14) {
                        BrandMark()
                        VStack(alignment: .leading, spacing: 2) {
                            Text("kotiya 管理后台").font(.headline)
                            Text("管理 kotiya.kz.ci 的留言和公告")
                                .font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 6)
                }
                Section("管理员登录") {
                    TextField("账号名或邮箱", text: $email)
                        .textContentType(.username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .submitLabel(.next)
                    SecureField("密码", text: $password)
                        .textContentType(.password)
                        .submitLabel(.go)
                        .onSubmit { submitLogin() }
                }
                if let err = store.errorText {
                    Section { Text(err).foregroundStyle(.red) }
                }
                Section {
                    Button {
                        submitLogin()
                    } label: {
                        HStack {
                            Spacer()
                            if store.busy { ProgressView() } else { Text("登录").bold() }
                            Spacer()
                        }
                    }
                    .disabled(store.busy || email.trimmingCharacters(in: .whitespaces).isEmpty || password.isEmpty)
                }
            }
            .navigationTitle("管理后台")
            .onAppear { if email.isEmpty { email = store.email } }
        }
    }
    private func submitLogin() {
        guard !store.busy,
              !email.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !password.isEmpty else { return }
        Task { await store.login(email: email, password: password) }
    }
}

struct MessagesView: View {
    @Environment(\.colorScheme) var scheme
    @Environment(\.horizontalSizeClass) private var sizeClass
    @EnvironmentObject var store: AdminStore
    @State private var pendingDelete: GuestMessage?
    @State private var messageQuery = ""
    @State private var selected: Set<Int> = []
    @State private var selecting = false
    @State private var confirmBatchDelete = false
    @State private var batchDeleting = false
    /// v2.2.1：搜索真过滤（v2.2.0 只有搜索框，列表没过滤，等于没做）
    private var filteredMessages: [GuestMessage] {
        let q = messageQuery.trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return store.messages }
        return store.messages.filter {
            $0.name.localizedCaseInsensitiveContains(q)
                || $0.text.localizedCaseInsensitiveContains(q)
        }
    }
    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 16) {
                    if store.messagesLoading, let cache = store.cacheText {
                        Text(cache).font(.caption).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if let err = store.messagesError {
                        Text(err).font(.caption).foregroundStyle(.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    heroCard
                    WeatherMapCard()
                    // 平板/横屏统计卡一行四张，手机两张
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 14)], spacing: 14) {
                        StatCard(title: "注册用户", value: "\(store.allUsers.count)", colors: [Color(red:0.85,green:0.9,blue:1), Color(red:0.93,green:0.95,blue:1)])
                        StatCard(title: "网盘文件", value: "\(store.driveFiles.count)", colors: [Color(red:1,green:0.9,blue:0.92), Color(red:1,green:0.95,blue:0.96)])
                        StatCard(title: "页面版本", value: store.pageVersion, colors: [Color(red:0.88,green:0.97,blue:0.9), Color(red:0.94,green:1,blue:0.95)])
                        StatCard(title: "开屏视频", value: store.gateEnabled ? "开" : "关", colors: [Color(red:1,green:0.95,blue:0.85), Color(red:1,green:0.98,blue:0.92)])
                    }
                    if filteredMessages.isEmpty {
                        if store.messagesLoading && !store.messagesLoaded {
                            VStack(spacing: 10) { ProgressView(); Text("留言加载中…").foregroundStyle(.secondary) }
                                .padding(.top, 40)
                        } else if store.messagesError != nil && !store.messagesLoaded {
                            ContentUnavailableView("留言加载失败", systemImage: "wifi.slash",
                                                   description: Text("下拉重试，不是没有留言。"))
                                .padding(.top, 40)
                        } else {
                            ContentUnavailableView(messageQuery.isEmpty ? "还没有留言" : "没搜到留言",
                                                   systemImage: "text.bubble",
                                                   description: Text(messageQuery.isEmpty
                                                       ? "有人在网站留言后会出现在这里。"
                                                       : "只搜索最近 1000 条，换个关键词试试。"))
                                .padding(.top, 40)
                        }
                    } else if sizeClass == .regular {
                        // 平板留言卡自适应多列（每列至少 340pt）
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 340), spacing: 14)],
                                  alignment: .leading, spacing: 14) {
                            ForEach(Array(filteredMessages.enumerated()), id: \.element.id) { idx, m in
                                messageRow(idx: idx, m: m)
                            }
                        }
                    } else {
                        ForEach(Array(filteredMessages.enumerated()), id: \.element.id) { idx, m in
                            messageRow(idx: idx, m: m)
                        }
                    }
                }
                .padding(16)
                .frame(maxWidth: 1200)
                .frame(maxWidth: .infinity)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("留言")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    if selecting {
                        Button(batchDeleting ? "删除中…" : "删除所选（\(selected.count)）", role: .destructive) {
                            confirmBatchDelete = true
                        }
                        .disabled(selected.isEmpty || batchDeleting)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button(selecting ? "完成" : "批量删") {
                        selecting.toggle()
                        if !selecting { selected.removeAll() }
                    }
                    .disabled(batchDeleting)
                }
            }
            .confirmationDialog("删掉选中的 \(selected.count) 条留言？所有人那边都会消失。",
                                isPresented: $confirmBatchDelete, titleVisibility: .visible) {
                Button("删除", role: .destructive) {
                    let ids = Array(selected)
                    batchDeleting = true
                    Task {
                        let failed = await store.deleteMessages(ids: ids)
                        selected = Set(failed)
                        if failed.isEmpty { selecting = false }
                        batchDeleting = false
                    }
                }
                Button("取消", role: .cancel) {}
            }
            .searchable(text: $messageQuery, prompt: "搜索最近 1000 条留言")
            .task { if !store.messagesLoaded { await store.loadMessages() } }
            .refreshable { await store.loadMessages() }
            .animation(.spring(response: 0.45, dampingFraction: 0.85), value: store.messages.count)
            .confirmationDialog("删掉这条留言？所有人那边都会消失。",
                                isPresented: Binding(
                                    get: { pendingDelete != nil },
                                    set: { if !$0 { pendingDelete = nil } }),
                                titleVisibility: .visible) {
                Button("删除", role: .destructive) {
                    if let m = pendingDelete {
                        Task { await store.deleteMessage(m) }
                    }
                    pendingDelete = nil
                }
                Button("取消", role: .cancel) { pendingDelete = nil }
            }
        }
    }

    @ViewBuilder private func messageRow(idx: Int, m: GuestMessage) -> some View {
        HStack(alignment: .top, spacing: 10) {
            if selecting {
                Button {
                    if selected.contains(m.id) { selected.remove(m.id) }
                    else { selected.insert(m.id) }
                } label: {
                    Image(systemName: selected.contains(m.id)
                          ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(selected.contains(m.id)
                            ? Color(red: 1, green: 0.54, blue: 0.54) : .secondary)
                }
                .buttonStyle(.borderless)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
                .accessibilityLabel(selected.contains(m.id) ? "取消选中这条留言" : "选中这条留言")
                .padding(.top, 6)
            }
            MessageCard(message: m) { pendingDelete = m }
        }
        .modifier(StaggerIn(index: idx))
    }

    /// 深灰英雄卡：品牌字 + 留言总数大数字 + 黄色齿轮。
    private var heroCard: some View {
        HStack(alignment: .center, spacing: 16) {
            VStack(alignment: .leading, spacing: 4) {
                Text("KO. TIYA.")
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .foregroundStyle(scheme == .dark ? Color(white: 0.65) : Color(white: 0.32))
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text("\(store.messageTotal)")
                        .font(.system(size: 44, weight: .bold, design: .rounded))
                        .foregroundStyle(scheme == .dark ? .white : .black)
                        .contentTransition(.numericText())
                    Text("条留言").foregroundStyle(scheme == .dark ? Color(white: 0.7) : Color(white: 0.35))
                }
                Text("kotiya.kz.ci").font(.caption.monospaced())
                    .foregroundStyle(scheme == .dark ? Color(white: 0.6) : Color(white: 0.32))
            }
            Spacer()
            SpinningGear()
        }
        .padding(20)
        .background(LinearGradient(colors: scheme == .dark ? [Color(red:0.08,green:0.08,blue:0.1), Color(red:0.14,green:0.13,blue:0.16)] : [Color(red:0.82,green:0.85,blue:0.98), Color(red:0.93,green:0.94,blue:1)], startPoint: .topLeading, endPoint: .bottomTrailing), in: RoundedRectangle(cornerRadius: 36))
        .shadow(color: .black.opacity(0.18), radius: 14, y: 6)
    }
}

/// 留言卡片：头像首字、名字、时间、正文、删除。
struct MessageCard: View {
    let message: GuestMessage
    var onDelete: () -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                Text(String((message.name.isEmpty ? "路" : message.name).prefix(1)))
                    .font(.headline)
                    .frame(width: 38, height: 38)
                    .background(Color(red: 0.09, green: 0.25, blue: 0.81).opacity(0.14),
                                in: Circle())
                    .foregroundStyle(Color(red: 0.09, green: 0.25, blue: 0.81))
                VStack(alignment: .leading, spacing: 1) {
                    Text(message.name.isEmpty ? "路过的人" : message.name)
                        .font(.subheadline.bold())
                    Text(message.dateText).font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                Button(role: .destructive, action: onDelete) {
                    Image(systemName: "trash").font(.subheadline)
                        .frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("删除 \(message.name.isEmpty ? "路过的人" : message.name) 的留言")
            }
            Text(message.text).font(.body)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemGroupedBackground),
                    in: RoundedRectangle(cornerRadius: 32))
        .shadow(color: .black.opacity(0.05), radius: 8, y: 3)
    }
}

struct AnnouncementView: View {
    @EnvironmentObject var store: AdminStore
    @State private var published = false
    @State private var confirmClear = false
    private let maxLength = 200
    var body: some View {
        let count = store.announcement.count
        let over = count > maxLength
        NavigationStack {
            Form {
                Section("首页公告") {
                    TextField("输入公告内容", text: $store.announcement, axis: .vertical)
                        .lineLimit(2...5)
                    HStack {
                        Spacer()
                        Text("\(count) / \(maxLength)")
                            .font(.caption)
                            .foregroundStyle(over ? Color.red : Color.secondary)
                    }
                }
                if let err = store.announcementError {
                    Section { Text(err).foregroundStyle(.red) }
                }
                if !store.announcementLoaded {
                    Section {
                        Text(store.announcementLoading ? "加载中…" : "下拉刷新后再发布")
                            .font(.caption).foregroundStyle(.secondary)
                    }
                }
                Section {
                    Button {
                        Task { published = await store.publishAnnouncement() }
                    } label: {
                        HStack {
                            Spacer()
                            if store.busy { ProgressView() } else { Text("发布").bold() }
                            Spacer()
                        }
                    }
                    .disabled(store.busy || !store.announcementLoaded || over)
                    Button("撤下", role: .destructive) {
                        confirmClear = true
                    }
                    .frame(maxWidth: .infinity)
                    .disabled(store.busy || !store.announcementLoaded)
                }
            }
            .frame(maxWidth: 900).frame(maxWidth: .infinity)
            .navigationTitle("公告")
            .task { if !store.announcementLoaded { await store.loadAnnouncement() } }
            .refreshable { await store.loadAnnouncement() }
            .alert("已发布", isPresented: $published) {
                Button("好", role: .cancel) {}
            }
            .confirmationDialog("撤下当前公告？", isPresented: $confirmClear, titleVisibility: .visible) {
                Button("撤下", role: .destructive) {
                    store.announcement = ""
                    Task { _ = await store.publishAnnouncement() }
                }
                Button("取消", role: .cancel) {}
            }
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var store: AdminStore
    @Environment(\.scenePhase) private var scenePhase
    @State private var showPreview = false
    @AppStorage("faceIDLock") private var faceIDLock = false
    @AppStorage("siteAccountName") private var siteName = ""
    @State private var sitePass = ""
    @FocusState private var sitePassFocused: Bool
    @State private var sitePassStatus = ""
    @State private var csvURL: URL?
    @State private var showCSVShare = false
    @State private var confirmLogout = false
    var body: some View {
        NavigationStack {
            Form {
                Section("站点") {
                    LabeledContent("域名", value: "kotiya.kz.ci")
                    LabeledContent("留言", value: "\(store.messageTotal)")
                    Button {
                        showPreview = true
                    } label: {
                        Label("在线预览", systemImage: "safari")
                    }
                    Link(destination: URL(string: "https://kotiya.kz.ci")!) {
                        Label("浏览器打开", systemImage: "arrow.up.forward.app")
                    }
                }
                Section("更多") {
                    NavigationLink("操作日志") { AuditLogView() }
                    NavigationLink("定时公告") { ScheduleView() }
                    NavigationLink("回收站") { TrashView() }
                    NavigationLink("天气地图") { ScrollView { WeatherMapCard().padding(16) }.navigationTitle("天气地图") }
                    Button("导出 CSV") {
                        csvURL = store.makeCSVFile()
                        showCSVShare = csvURL != nil
                    }
                }
                Section("安全与通知") {
                    Toggle("面容锁", isOn: $faceIDLock)
                    LabeledContent("新留言通知", value: store.notifyStatus)
                    Button(store.notifyStatus == "已开启" ? "通知已开启"
                           : store.notifyStatus.hasPrefix("已拒绝") ? "前往系统设置"
                           : "开启通知") {
                        if store.notifyStatus.hasPrefix("已拒绝"),
                           let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        } else { store.requestNotify() }
                    }
                    .disabled(store.notifyStatus == "已开启")
                }
                Section("开屏视频") {
                    Toggle("启用开屏视频", isOn: $store.gateEnabled)
                        .disabled(!store.gateLoaded)
                        .onChange(of: store.gateEnabled) { _, v in Task { await store.saveGate(v) } }
                    if !store.gateLoaded {
                        Button("重新加载") { Task { await store.loadGate() } }
                    }
                }
                if let err = store.settingsError {
                    Section { Text(err).foregroundStyle(.red).font(.caption) }
                }
                Section("预览账号") {
                    TextField("账号名", text: $siteName).autocorrectionDisabled()
                    SecureField("密码", text: $sitePass)
                        .focused($sitePassFocused)
                        .onSubmit { saveSitePass() }
                        .onChange(of: sitePassFocused) { _, focused in
                            if !focused { saveSitePass() }
                        }
                    if !sitePassStatus.isEmpty {
                        Text(sitePassStatus).font(.caption).foregroundStyle(.secondary)
                    }
                }
                Section("账号") {
                    LabeledContent("管理员", value: store.email)
                    Button("退出登录", role: .destructive) { confirmLogout = true }
                }
                Section {
                    Text("kotiya 管理 2.9.0")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .confirmationDialog("退出登录？", isPresented: $confirmLogout, titleVisibility: .visible) {
                Button("退出", role: .destructive) { store.logout() }
                Button("取消", role: .cancel) {}
            }
            .frame(maxWidth: 900).frame(maxWidth: .infinity)
            .navigationTitle("设置")
            .refreshable { await store.refreshAll() }
            .sheet(isPresented: $showCSVShare) {
                if let csvURL { ShareSheet(items: [csvURL]) }
            }
            .onAppear {
                // 旧版明文密码迁入 Keychain，写入成功才清除
                if let old = UserDefaults.standard.string(forKey: "siteAccountPass"), !old.isEmpty {
                    if Keychain.set(old, key: "siteAccountPass") {
                        UserDefaults.standard.removeObject(forKey: "siteAccountPass")
                    }
                }
                if sitePass.isEmpty { sitePass = Keychain.get("siteAccountPass") ?? "" }
            }
            .fullScreenCover(isPresented: $showPreview) {
                NavigationStack {
                    AdminWebPreview(token: store.token ?? "", siteName: siteName, sitePass: sitePass)
                        .navigationTitle("在线预览")
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .topBarLeading) {
                                Button("关闭") { showPreview = false }
                                    .accessibilityLabel("关闭在线预览")
                            }
                        }
                }
            }
            // 快捷方式「在线预览」跳进来时自动打开预览
            .onAppear {
                if UserDefaults.standard.bool(forKey: "pendingPreview") {
                    UserDefaults.standard.removeObject(forKey: "pendingPreview")
                    showPreview = true
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .kotiyaOpenPreview)) { _ in
                UserDefaults.standard.removeObject(forKey: "pendingPreview")
                showPreview = true
            }
            .task { await store.refreshNotifyStatus() }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active { Task { await store.refreshNotifyStatus() } }
            }
        }
    }
    private func saveSitePass() {
        if sitePass.isEmpty {
            Keychain.delete("siteAccountPass")
            sitePassStatus = "普通账号密码已清除。"
        } else if Keychain.set(sitePass, key: "siteAccountPass") {
            sitePassStatus = "普通账号密码已保存到钥匙串。"
        } else {
            sitePassStatus = "密码没存进钥匙串，稍后重试。"
        }
    }
}

/// 系统分享面板（分享真 .csv 文件）。
struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

struct AdminWebPreview: UIViewRepresentable {
    let token: String
    var siteName: String = ""
    var sitePass: String = ""
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .nonPersistent()  // 预览数据隔离，关闭即弃，不残留 token
        // JS 字符串一律 JSON 编码转义（密码含引号/反斜杠不再破脚本）
        func jsStr(_ v: String) -> String {
            (try? JSONSerialization.data(withJSONObject: [v]))
                .flatMap { String(data: $0, encoding: .utf8) }
                .map { String($0.dropFirst().dropLast()) } ?? "\"\""
        }
        var js = "if(location.origin==='https://kotiya.kz.ci'){"
        if !token.isEmpty { js += "try{localStorage.setItem('kotiya-admin-token'," + jsStr(token) + ");}catch(e){}" }
        if !siteName.isEmpty && !sitePass.isEmpty {
            js += """
            try {
              if (!sessionStorage.getItem('kotiya-preview-login')) {
                sessionStorage.setItem('kotiya-preview-login', '1');
                var existing = null;
                try { existing = JSON.parse(localStorage.getItem('kotiya-user') || 'null'); } catch (e) {}
                if (!(existing && existing.token && existing.name === \(jsStr(siteName)))) {
                  var n = \(jsStr(siteName)).trim().toLowerCase();
                  var emPromise;
                  if (/^[a-z0-9]+$/.test(n)) {
                    emPromise = Promise.resolve(n + '@kotiya.local');
                  } else {
                    var bytes = new TextEncoder().encode(n);
                    if (bytes.length <= 28) {
                      emPromise = Promise.resolve('u' + Array.from(bytes).map(function(b){ return b.toString(16).padStart(2,'0'); }).join('') + '@kotiya.local');
                    } else {
                      emPromise = crypto.subtle.digest('SHA-256', bytes).then(function(h){
                        return 'u' + Array.from(new Uint8Array(h)).slice(0,28).map(function(b){ return b.toString(16).padStart(2,'0'); }).join('') + '@kotiya.local';
                      });
                    }
                  }
                  emPromise.then(function(em){
                    return fetch('https://zfiadjblxybzfgqmdsby.supabase.co/auth/v1/token?grant_type=password',
                      {method:'POST',
                       headers:{'apikey':'sb_publishable_N9uKbceVZGmv79sWJAgISA_mEmyIrzm','Content-Type':'application/json'},
                       body:JSON.stringify({email:em, password:\(jsStr(sitePass))})})
                      .then(function(r){ return r.json(); })
                      .then(function(j){
                        if (j.access_token) {
                          localStorage.setItem('kotiya-user', JSON.stringify(
                            {name:\(jsStr(siteName)), email:em, token:j.access_token, refresh:j.refresh_token || null}));
                          location.reload();
                        }
                      });
                  }).catch(function(){});
                }
              }
            } catch (e) {}
            """
        }
        js += "}"
        if js.count > 45 {
            config.userContentController.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        let web = WKWebView(frame: .zero, configuration: config)
        let cb = Int(Date().timeIntervalSince1970)
        if let url = URL(string: "https://kotiya.kz.ci/?admin-preview=1&cb=\(cb)#/admin") { web.load(URLRequest(url: url)) }
        return web
    }
    func updateUIView(_ web: WKWebView, context: Context) {}
}

// MARK: - 动效组件

/// KO. / TIYA. 品牌字，字母逐个弹簧弹入，黄色齿轮角标旋转入场。
struct BrandMark: View {
    @State private var shown = false
    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            VStack(alignment: .leading, spacing: -2) {
                HStack(spacing: 1) {
                    ForEach(Array("KO".enumerated()), id: \.offset) { i, ch in
                        Text(String(ch)).offset(y: shown ? 0 : 14)
                            .opacity(shown ? 1 : 0)
                            .animation(.spring(response: 0.45, dampingFraction: 0.6)
                                .delay(Double(i) * 0.07), value: shown)
                    }
                    Circle().fill(.primary).frame(width: 6, height: 6)
                        .scaleEffect(shown ? 1 : 0)
                        .animation(.spring(response: 0.4, dampingFraction: 0.5)
                            .delay(0.18), value: shown)
                }
                HStack(spacing: 1) {
                    ForEach(Array("TIYA".enumerated()), id: \.offset) { i, ch in
                        Text(String(ch)).offset(y: shown ? 0 : 14)
                            .opacity(shown ? 1 : 0)
                            .animation(.spring(response: 0.45, dampingFraction: 0.6)
                                .delay(0.12 + Double(i) * 0.07), value: shown)
                    }
                    Circle().fill(.primary).frame(width: 6, height: 6)
                        .scaleEffect(shown ? 1 : 0)
                        .animation(.spring(response: 0.4, dampingFraction: 0.5)
                            .delay(0.45), value: shown)
                }
            }
            .font(.system(size: 26, weight: .heavy, design: .rounded))
            .foregroundStyle(.secondary)
            Image(systemName: "gearshape.fill")
                .font(.system(size: 17))
                .foregroundStyle(Color(red: 1, green: 0.85, blue: 0))
                .rotationEffect(.degrees(shown ? 0 : -120))
                .scaleEffect(shown ? 1 : 0)
                .animation(.spring(response: 0.55, dampingFraction: 0.6)
                    .delay(0.5), value: shown)
                .offset(x: 10, y: 6)
        }
        .padding(.trailing, 12)
        .onAppear { shown = true }
    }
}

/// 列表行逐个淡入上浮。
struct StaggerIn: ViewModifier {
    let index: Int
    @State private var shown = false
    func body(content: Content) -> some View {
        content
            .opacity(shown ? 1 : 0)
            .offset(y: shown ? 0 : 12)
            .onAppear {
                withAnimation(.spring(response: 0.45, dampingFraction: 0.85)
                    .delay(min(Double(index), 12) * 0.045)) { shown = true }
            }
    }
}

/// 切页时内容淡入上浮。
struct TabIn: ViewModifier {
    let active: Bool
    func body(content: Content) -> some View {
        content
            .opacity(active ? 1 : 0)
            .offset(y: active ? 0 : 16)
            .animation(.spring(response: 0.45, dampingFraction: 0.85), value: active)
    }
}

/// 黄色齿轮缓慢持续旋转。
struct SpinningGear: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var angle = 0.0
    var body: some View {
        Image(systemName: "gearshape.fill")
            .font(.system(size: 54))
            .foregroundStyle(Color(red: 1, green: 0.85, blue: 0))
            .rotationEffect(.degrees(angle))
            .onAppear {
                guard !reduceMotion else { return }
                withAnimation(.linear(duration: 14).repeatForever(autoreverses: false)) {
                    angle = 360
                }
            }
    }
}

/// v2.3.2 网盘分类：用户上传 / 学习同步包 / 学习媒体（折叠）/ 头像 / 其他，
/// 哈希文件名给中文注解，顶部汇总卡 + 搜索，媒体几千条不一次渲染。
struct DriveView: View {
    @EnvironmentObject var store: AdminStore
    @State private var pendingDelete: DriveFile?
    @State private var previewURL: IdentifiableURL?
    @State private var previewingName: String?
    @State private var query = ""
    @State private var mediaExpanded = false
    @State private var mediaLimit = 50
    @State private var systemExpanded = false  // 系统文件默认收起，网盘页只看用户文件

    private struct Category {
        let title: String; let icon: String; let note: String
        let files: [DriveFile]; let deletable: Bool
        var legacy = false  // v2.3.4：旧路径区，行内标注「旧路径」
    }
    /// 旧路径：迁移前 files/、anki/ 根路径，或旧路径区里的文件（根目录/avatars/ 等）。
    private func isLegacyPath(_ f: DriveFile, _ cat: Category) -> Bool {
        cat.legacy || f.name.hasPrefix("files/") || f.name.hasPrefix("anki/")
    }
    private func isMedia(_ f: DriveFile) -> Bool {
        f.name.contains("/media/") || f.name.hasPrefix("media/")
    }
    private var allCategories: [Category] {
        // v2.3.4：新路径 <uid>/files/ 进网盘文件区；旧路径 files/、根目录、
        // avatars/ 等单独标注显示，不再沉进系统文件的「其他」里藏没。
        let user = store.driveFiles.filter {
            $0.name.contains("/files/") && !$0.name.hasPrefix("files/")
        }
        let legacy = store.driveFiles.filter {
            $0.name.hasPrefix("files/") || !$0.name.contains("/files/")
        }
        return [
            Category(title: "网盘文件（用户上传）", icon: "doc",
                     note: "用户在网站网盘上传的文件，可点开预览、可删除。",
                     files: user, deletable: true),
            Category(title: "旧路径网盘文件", icon: "archivebox",
                     note: "迁移前旧路径（files/、根目录、avatars/ 等）下的用户文件，单独列在这里，不藏进系统文件；可预览、可删除，删前请确认。",
                     files: legacy, deletable: true, legacy: true),
            Category(title: "学习同步包", icon: "graduationcap",
                     note: "学习区同步数据，防误删，不提供删除。",
                     files: store.ankiFiles.filter { !isMedia($0) }, deletable: false),
            Category(title: "学习媒体", icon: "photo.on.rectangle",
                     note: "卡片图片/音频，文件名是哈希，默认折叠；请勿手动删除。",
                     files: store.ankiFiles.filter { isMedia($0) }, deletable: false),
            Category(title: "头像", icon: "person.crop.circle",
                     note: "用户头像（assets 桶），只查看。",
                     files: store.avatarFiles, deletable: false),
        ]
    }
    private func matches(_ f: DriveFile, _ cat: Category) -> Bool {
        query.isEmpty
            || f.name.localizedCaseInsensitiveContains(query)
            || cat.title.localizedCaseInsensitiveContains(query)
            || displayName(f, cat).localizedCaseInsensitiveContains(query)
            || (isLegacyPath(f, cat) && "旧路径".localizedCaseInsensitiveContains(query))
    }
    private func sizeText(_ bytes: Int64) -> String {
        bytes > 0 ? ByteCountFormatter.string(fromByteCount: bytes, countStyle: .file) : "大小未知"
    }
    /// 哈希名（≥16 位十六进制）给中文名，普通文件保留原名。
    private func displayName(_ f: DriveFile, _ cat: Category) -> String {
        let base = (f.name as NSString).lastPathComponent
        let stem = (base as NSString).deletingPathExtension
        let ext = (base as NSString).pathExtension
        let isHash = stem.count >= 16 && stem.allSatisfy { $0.isHexDigit }
        guard isHash else { return base }
        let kind = cat.title.hasPrefix("学习媒体") ? "学习媒体文件"
            : cat.title.hasPrefix("学习同步") ? "学习同步文件"
            : cat.title.hasPrefix("旧路径") ? "旧路径文件"
            : cat.title.hasPrefix("头像") ? "用户头像" : "文件"
        return ext.isEmpty ? kind : "\(kind)（\(ext.uppercased())）"
    }
    private func subText(_ f: DriveFile, _ cat: Category) -> String {
        let base = (f.name as NSString).lastPathComponent
        let stem = (base as NSString).deletingPathExtension
        var parts: [String] = []
        if isLegacyPath(f, cat) { parts.append("旧路径") }
        let dir = (f.name as NSString).deletingLastPathComponent
        if !dir.isEmpty && dir != "." { parts.append(dir) }
        if stem.count >= 16 && stem.allSatisfy({ $0.isHexDigit }) {
            parts.append("哈希 \(stem.prefix(8))…")
        }
        parts.append(sizeText(f.size))
        return parts.joined(separator: " · ")
    }

    @ViewBuilder
    private func fileRow(_ f: DriveFile, _ cat: Category) -> some View {
        HStack {
            Image(systemName: cat.icon).foregroundStyle(.secondary)
            if cat.deletable {
                Button {
                    previewingName = f.name
                    Task {
                        let url = await store.signedURL(path: f.name)
                        guard previewingName == f.name else { return }
                        previewingName = nil
                        previewURL = url.map(IdentifiableURL.init)
                    }
                } label: {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(displayName(f, cat)).lineLimit(1)
                        Text(subText(f, cat)).font(.caption)
                            .foregroundStyle(.secondary).lineLimit(1)
                    }
                    .frame(minHeight: 44, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .foregroundStyle(.primary)
                .accessibilityLabel("预览文件 \(displayName(f, cat))")
            } else {
                VStack(alignment: .leading, spacing: 1) {
                    Text(displayName(f, cat)).lineLimit(1)
                    Text(subText(f, cat)).font(.caption)
                        .foregroundStyle(.secondary).lineLimit(1)
                }
                .frame(minHeight: 44, alignment: .leading)
            }
            Spacer()
            if previewingName == f.name { ProgressView() }
            if f.isProtected && !f.isTrash {
                Label("受保护", systemImage: "lock.fill")
                    .font(.caption).foregroundStyle(.secondary)
                    .accessibilityLabel("受保护，只看不删")
            } else if cat.deletable {
                Button(role: .destructive) { pendingDelete = f } label: {
                    Image(systemName: "trash")
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("删除文件 \(displayName(f, cat))")
            }
        }
    }

    @ViewBuilder
    private func categorySection(_ cat: Category) -> some View {
        let shown = cat.files.filter { matches($0, cat) }
        if query.isEmpty || !shown.isEmpty {
                Section {
                    if cat.title == "学习媒体" && !mediaExpanded && query.isEmpty {
                        Button {
                            mediaExpanded = true
                        } label: {
                            HStack {
                                Text("已折叠：共 \(cat.files.count) 个 · \(sizeText(cat.files.reduce(Int64(0)) { $0 + $1.size }))")
                                Spacer()
                                Text("展开").foregroundStyle(.secondary)
                                Image(systemName: "chevron.right")
                                    .foregroundStyle(.secondary)
                            }
                            .frame(minHeight: 44).contentShape(Rectangle())
                        }
                        .foregroundStyle(.primary)
                    } else if shown.isEmpty {
                        Text("暂无").foregroundStyle(.secondary)
                    } else {
                        let limit = cat.title == "学习媒体" ? mediaLimit : shown.count
                        ForEach(Array(shown.prefix(limit))) { f in
                            fileRow(f, cat)
                        }
                        if cat.title == "学习媒体" && shown.count > mediaLimit {
                            Button("再显示 50 个（已显示 \(min(mediaLimit, shown.count))/\(shown.count)）") {
                                mediaLimit += 50
                            }
                        }
                        if cat.title == "学习媒体" && mediaExpanded && query.isEmpty {
                            Button("收起学习媒体") {
                                mediaExpanded = false; mediaLimit = 50
                            }
                        }
                    }
                } header: {
                    Text("\(cat.title)（\(cat.files.count)）")
            } footer: {
                Text(cat.note)
            }
        }
    }

    var body: some View {
        let cats = allCategories
        let userCat = cats[0]
        let legacyCat = cats[1]
        let systemCats = Array(cats.dropFirst(2))
        let systemCount = systemCats.reduce(0) { $0 + $1.files.count }
        let systemSize = systemCats.reduce(Int64(0)) { $0 + $1.files.reduce(Int64(0)) { $0 + $1.size } }
        let totalSize = cats.reduce(Int64(0)) { $0 + $1.files.reduce(Int64(0)) { $0 + $1.size } }
        NavigationStack {
            Form {
                Section("汇总") {
                    LabeledContent("网盘文件", value: "\(userCat.files.count + legacyCat.files.count) 个 · \(sizeText((userCat.files + legacyCat.files).reduce(Int64(0)) { $0 + $1.size }))")
                    if !legacyCat.files.isEmpty {
                        LabeledContent("其中旧路径", value: "\(legacyCat.files.count) 个")
                    }
                    LabeledContent("总占用（含系统文件）", value: sizeText(totalSize))
                    if store.driveLoading, let cache = store.cacheText {
                        Text(cache).font(.caption).foregroundStyle(.secondary)
                    } else if store.driveLoading && !store.driveLoaded {
                        Text("加载中…").foregroundStyle(.secondary)
                    } else if store.driveError != nil && !store.driveLoaded {
                        Text("加载失败，下拉重试").foregroundStyle(.secondary)
                    }
                }
                if query.isEmpty {
                    // 默认显示用户网盘文件+旧路径文件，学习同步/媒体/头像收进系统文件
                    categorySection(userCat)
                    if !legacyCat.files.isEmpty { categorySection(legacyCat) }
                    Section {
                        Button {
                            systemExpanded.toggle()
                        } label: {
                            HStack {
                                Label("系统文件", systemImage: "gearshape.2")
                                Spacer()
                                Text("\(systemCount) 个 · \(sizeText(systemSize))")
                                    .foregroundStyle(.secondary)
                                Image(systemName: systemExpanded ? "chevron.down" : "chevron.right")
                                    .foregroundStyle(.secondary)
                            }
                            .frame(minHeight: 44).contentShape(Rectangle())
                        }
                        .foregroundStyle(.primary)
                        .accessibilityLabel(systemExpanded ? "收起系统文件" : "展开系统文件")
                    } footer: {
                        Text("学习同步包、学习媒体、头像等系统生成的文件，平时不用看，请勿手动删除。")
                    }
                    if systemExpanded {
                        ForEach(systemCats, id: \.title) { cat in categorySection(cat) }
                    }
                } else {
                    // 搜索时跨全部分类找（含系统文件）
                    ForEach(cats, id: \.title) { cat in categorySection(cat) }
                }
                if let err = store.driveError {
                    Section { Text(err).foregroundStyle(.red) }
                }
            }
            .frame(maxWidth: 900).frame(maxWidth: .infinity)
            .navigationTitle("网盘")
            .searchable(text: $query, prompt: "搜文件名或分类")
            .task { if !store.driveLoaded { await store.loadDrive() } }
            .sheet(item: $previewURL) { item in SafariSheet(url: item.url).ignoresSafeArea() }
            .refreshable { await store.loadDrive() }
            .confirmationDialog("把这个文件移到回收站？", isPresented: Binding(
                get: { pendingDelete != nil },
                set: { if !$0 { pendingDelete = nil } }), titleVisibility: .visible) {
                Button("移到回收站", role: .destructive) {
                    if let f = pendingDelete { Task { await store.deleteDriveFile(f) } }
                    pendingDelete = nil
                }
                Button("取消", role: .cancel) { pendingDelete = nil }
            }
        }
    }
}

/// 启动动画：深红背景，图标放大定格，齿轮飞右上角，TIYA. 掉落，K 上升离开，颗粒散开进后台。
struct LaunchOverlay: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase = 0
    var onDone: () -> Void
    var body: some View {
        GeometryReader { geo in
            ZStack {
                Color(red: 0.23, green: 0.05, blue: 0.05)
                    .opacity(phase >= 3 ? 0 : 1)
                if phase >= 2 {
                    ParticlesView()
                }
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 6) {
                        Text("K").font(.system(size: 76, weight: .heavy, design: .rounded))
                            .foregroundStyle(Color(white: 0.92))
                            .offset(y: phase >= 2 ? -geo.size.height * 0.62 : 0)
                        SpinningGearIcon(size: phase >= 2 ? 26 : 62)
                            .foregroundStyle(Color(red: 1, green: 0.54, blue: 0.54))
                            .offset(x: phase >= 2 ? geo.size.width * 0.34 : 0,
                                    y: phase >= 2 ? -geo.size.height * 0.40 : 0)
                    }
                    HStack(spacing: 2) {
                        ForEach(Array("TIYA.".enumerated()), id: \.offset) { i, ch in
                            Text(String(ch))
                                .font(.system(size: 60, weight: .heavy, design: .rounded))
                                .foregroundStyle(Color(red: 1, green: 0.54, blue: 0.54))
                                .offset(y: phase >= 2 ? geo.size.height * 0.62 : 0)
                                .animation(.spring(response: 0.7, dampingFraction: 0.85)
                                    .delay(Double(i) * 0.09), value: phase)
                        }
                    }
                }
                .scaleEffect(phase == 0 ? 0.55 : 1)
                .opacity(phase == 0 ? 0 : 1)
            }
            .blur(radius: phase >= 3 ? 24 : 0)
            .opacity(phase >= 3 ? 0 : 1)
            .ignoresSafeArea()
            .onAppear {
                if reduceMotion { onDone(); return }
                withAnimation(.spring(response: 0.4, dampingFraction: 0.75)) { phase = 1 }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    withAnimation(.spring(response: 0.5, dampingFraction: 0.85)) { phase = 2 }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                    withAnimation(.easeOut(duration: 0.25)) { phase = 3 }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.85) { onDone() }
            }
        }
    }
}

/// 红色颗粒向外散开变淡。
struct ParticlesView: View {
    @State private var spread = false
    private let seeds: [(x: Double, y: Double, size: Double)] = ParticlesView.makeSeeds()
    private static func makeSeeds() -> [(x: Double, y: Double, size: Double)] {
        var result: [(x: Double, y: Double, size: Double)] = []
        for i in 0..<90 {
            let x: Double = Double((i * 37) % 100) / 100.0
            let y: Double = Double((i * 53) % 100) / 100.0
            let size: Double = Double(2 + (i * 7) % 6)
            result.append((x: x, y: y, size: size))
        }
        return result
    }
    var body: some View {
        GeometryReader { geo in
            ZStack {
                ForEach(Array(seeds.enumerated()), id: \.offset) { _, s in
                    Circle()
                        .fill(Color(red: 0.76, green: 0.23, blue: 0.23))
                        .frame(width: s.size, height: s.size)
                        .position(x: geo.size.width * (spread ? s.x : 0.5),
                                  y: geo.size.height * (spread ? s.y : 0.5))
                        .opacity(spread ? 0 : 0.9)
                }
            }
            .onAppear {
                withAnimation(.easeOut(duration: 0.9)) { spread = true }
            }
        }
    }
}

/// 启动全程持续转动的齿轮，进入应用页面后随遮罩消失停止。
struct SpinningGearIcon: View {
    let size: CGFloat
    @State private var angle = 0.0
    var body: some View {
        Image(systemName: "gearshape.fill")
            .font(.system(size: size))
            .foregroundStyle(Color(red: 1, green: 0.54, blue: 0.54))
            .rotationEffect(.degrees(angle))
            .animation(.spring(response: 0.7, dampingFraction: 0.85), value: size)
            .onAppear {
                withAnimation(.linear(duration: 2.4).repeatForever(autoreverses: false)) {
                    angle = 360
                }
            }
    }
}



struct UsersView: View {
    @EnvironmentObject var store: AdminStore
    @State private var query = ""
    var filtered: [AdminUser] {
        store.allUsers.filter { query.isEmpty || $0.name.localizedCaseInsensitiveContains(query) || ($0.account ?? "").localizedCaseInsensitiveContains(query) }
    }
    var body: some View {
        NavigationStack {
            List {
                if let e = store.usersError { Text(e).foregroundStyle(.red).font(.caption) }
                Section("全部注册用户（\(store.allUsers.count)）· 点用户设权限") {
                    if filtered.isEmpty {
                        Text(store.usersLoading && !store.usersLoaded ? "加载中…"
                             : store.usersError != nil && !store.usersLoaded ? "加载失败，下拉重试"
                             : query.isEmpty ? "暂无用户，下拉刷新" : "没搜到用户")
                            .foregroundStyle(.secondary)
                    }
                    ForEach(filtered) { u in
                        NavigationLink { UserDetailView(user: u) } label: {
                            HStack(spacing: 12) {
                                AsyncImage(url: URL(string: "https://zfiadjblxybzfgqmdsby.supabase.co/storage/v1/object/public/assets/avatars/" + ((u.name.lowercased() + ".jpg").addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? ""))) { img in
                                    img.resizable().scaledToFill()
                                } placeholder: {
                                    Text(String(u.name.prefix(1)).uppercased()).font(.headline)
                                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                                        .background(Color(red: 1, green: 0.54, blue: 0.54).opacity(0.25))
                                }
                                .frame(width: 42, height: 42).clipShape(Circle())
                            VStack(alignment: .leading, spacing: 2) {
                                Text(u.name).font(.headline)
                                Text("\(u.kind ?? "网站账号") · \(u.account ?? "")").font(.caption).foregroundStyle(.secondary)
                            }
                            }
                        }
                    }
                }
            }
            .frame(maxWidth: 900).frame(maxWidth: .infinity)
            .searchable(text: $query, prompt: "搜索用户")
            .navigationTitle("用户")
            .refreshable { await store.loadAllUsers() }
            .task { if store.allUsers.isEmpty { await store.loadAllUsers() } }
        }
    }
}

struct UserDetailView: View {
    @EnvironmentObject var store: AdminStore
    let user: AdminUser
    // 本地权限状态（快照 let 不更新，开关会弹回；成功后以本地值为准）
    @State private var permDrive: Bool
    @State private var permUpload: Bool
    @State private var permStudy: Bool
    init(user: AdminUser) {
        self.user = user
        _permDrive = State(initialValue: user.perm_drive ?? false)
        _permUpload = State(initialValue: user.perm_drive_upload ?? false)
        _permStudy = State(initialValue: user.perm_study ?? false)
    }
    @State private var status = ""
    @State private var mediaExpanded = false
    @State private var mediaLimit = 50
    @State private var savingPerms: Set<String> = []
    @State private var confirmDelete = false
    @State private var confirmReverify = false
    @Environment(\.dismiss) var dismiss
    var body: some View {
        Form {
            Section(user.name) {
                Text(user.account ?? "").font(.caption).foregroundStyle(.secondary)
                if user.is_admin == true { Text("管理员拥有全部权限") }
            }
            Section("权限") {
                permToggle("网盘进入", "drive", $permDrive)
                permToggle("网盘上传", "drive_upload", $permUpload)
                permToggle("学习区", "study", $permStudy)
            }
            Section {
                Button("重置学习验证") {
                    confirmReverify = true
                }
                if !status.isEmpty { Text(status).font(.caption).foregroundStyle(.secondary) }
            }
            userFilesSections
            if user.is_admin != true {
                Section {
                    Button("删除用户", role: .destructive) { confirmDelete = true }
                }
            }
        }
        .confirmationDialog("重新验证学习图案？", isPresented: $confirmReverify, titleVisibility: .visible) {
            Button("确认") {
                Task { status = await store.requireReverify(name: user.name) ? "已生效，下次进入学习区时验证" : "保存失败" }
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("\(user.name) 下次进入学习区时需要重新绘制解锁图案。")
        }
        .confirmationDialog("删除 \(user.name)？不可恢复。",
                            isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("删除", role: .destructive) {
                Task {
                    guard let account = user.account, !account.isEmpty else {
                        status = "缺少账号标识，无法删除"; return
                    }
                    if await store.deleteUser(account: account) {
                        await store.loadAllUsers(); dismiss()
                    } else { status = "删除失败，请稍后重试" }
                }
            }
            Button("取消", role: .cancel) {}
        }
        .frame(maxWidth: 900).frame(maxWidth: .infinity)
        .navigationTitle("用户详情")
        .task { if !store.driveLoaded { await store.loadDrive() } }
        .refreshable {
            await store.loadDrive()
            await store.loadAllUsers()
            if let fresh = store.allUsers.first(where: { $0.id == user.id }) {
                permDrive = fresh.perm_drive ?? false
                permUpload = fresh.perm_drive_upload ?? false
                permStudy = fresh.perm_study ?? false
            }
        }
    }
    private func sizeText(_ bytes: Int64) -> String {
        bytes > 0 ? ByteCountFormatter.string(fromByteCount: bytes, countStyle: .file) : "大小未知"
    }
    private func chineseName(_ f: DriveFile, kind: String) -> String {
        let base = (f.name as NSString).lastPathComponent
        let stem = (base as NSString).deletingPathExtension
        let ext = (base as NSString).pathExtension
        let isHash = stem.count >= 16 && stem.allSatisfy { $0.isHexDigit }
        guard isHash else { return base }
        return ext.isEmpty ? kind : "\(kind)（\(ext.uppercased())）"
    }
    @ViewBuilder private func userFileRow(_ f: DriveFile, kind: String, icon: String) -> some View {
        // v2.3.4：旧路径（files/、anki/、根目录等）行内标注，不和新路径混着看不出
        let legacy = f.name.hasPrefix("files/") || f.name.hasPrefix("anki/")
            || (!f.name.contains("/files/") && !f.name.contains("/anki/"))
        HStack {
            Image(systemName: icon).foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: 1) {
                Text(chineseName(f, kind: kind)).lineLimit(1)
                Text("\(legacy ? "旧路径 · " : "")\((f.name as NSString).deletingLastPathComponent) · \(sizeText(f.size))")
                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
            .frame(minHeight: 44, alignment: .leading)
        }
    }
    /// 按用户单独显示：他的学习区同步 + 他的网盘文件（v2.3.3）
    @ViewBuilder private var userFilesSections: some View {
        let files = store.filesForUser(user)
        Section("他的学习区同步") {
            if !store.driveLoaded {
                Text(store.driveLoading ? "文件列表加载中…" : "文件列表还没加载，下拉或进网盘页刷新")
                    .foregroundStyle(.secondary)
            } else if files.ankiSync.isEmpty && files.ankiMedia.isEmpty {
                Text("没匹配到他的学习同步数据。匹配按 uid 路径（<uid>/anki/），后端没返回 uid 时按账号名/显示名找；都没有说明他还没同步过，或文件不在这些路径下。")
                    .font(.caption).foregroundStyle(.secondary)
            } else {
                ForEach(files.ankiSync) { f in userFileRow(f, kind: "学习同步文件", icon: "graduationcap") }
                if !files.ankiMedia.isEmpty {
                    Button {
                        mediaExpanded.toggle()
                        if !mediaExpanded { mediaLimit = 50 }  // 收起重置分页
                    } label: {
                        HStack {
                            Text("学习媒体：共 \(files.ankiMedia.count) 个 · \(sizeText(files.ankiMedia.reduce(Int64(0)) { $0 + $1.size }))")
                            Spacer()
                            Text(mediaExpanded ? "收起" : "展开").foregroundStyle(.secondary)
                        }
                        .frame(minHeight: 44).contentShape(Rectangle())
                    }
                    .foregroundStyle(.primary)
                    if mediaExpanded {
                        ForEach(Array(files.ankiMedia.prefix(mediaLimit))) { f in
                            userFileRow(f, kind: "学习媒体文件", icon: "photo.on.rectangle")
                        }
                        if files.ankiMedia.count > mediaLimit {
                            Button("再显示 50 个（已显示 \(min(mediaLimit, files.ankiMedia.count))/\(files.ankiMedia.count)）") {
                                mediaLimit += 50
                            }
                        }
                    }
                }
            }
        }
        Section("他的网盘文件") {
            if !store.driveLoaded {
                Text(store.driveLoading ? "文件列表加载中…" : "文件列表还没加载")
                    .foregroundStyle(.secondary)
            } else if files.drive.isEmpty {
                Text("没匹配到他的网盘文件（<uid>/files/ 或旧路径 files/ 下没有，或后端没返回 uid 且路径里没有账号名）。")
                    .font(.caption).foregroundStyle(.secondary)
            } else {
                ForEach(files.drive) { f in userFileRow(f, kind: "文件", icon: "doc") }
            }
            if let by = files.matchedBy {
                Text("以上按\(by)匹配").font(.caption).foregroundStyle(.secondary)
            }
        }
    }
    @ViewBuilder func permToggle(_ label: String, _ key: String, _ value: Binding<Bool>) -> some View {
        Toggle(label, isOn: Binding(get: { user.is_admin == true || value.wrappedValue },
            set: { on in
                let old = value.wrappedValue
                value.wrappedValue = on
                savingPerms.insert(key)
                Task {
                    defer { savingPerms.remove(key) }
                    guard let account = user.account, !account.isEmpty else {
                        value.wrappedValue = old
                        status = "这个用户没有账号名，权限存不了（后端数据异常）"; return
                    }
                    let ok = await store.setPermission(account: account, perm: key, enabled: on)
                    if !ok { value.wrappedValue = old }
                    status = ok ? "已保存，下次对方进入时生效" : "保存失败，确认已登录"
                }
            }))
        .disabled(user.is_admin == true || savingPerms.contains(key))
    }
}




struct AuditLogView: View {
    @EnvironmentObject var store: AdminStore
    @State private var rows: [AuditEntry] = []
    @State private var loadFailed = false
    var body: some View {
        List {
            if loadFailed { Text("加载失败，下拉重试").foregroundStyle(.red) }
            if rows.isEmpty && !loadFailed {
                Text("暂无记录").foregroundStyle(.secondary)
            }
            ForEach(rows) { r in
                VStack(alignment: .leading, spacing: 3) {
                    HStack {
                        Text("\(r.action) · \(r.target)").font(.subheadline.bold())
                        Spacer()
                        Text(r.dateText).font(.caption2).foregroundStyle(.secondary)
                    }
                    Text("\(r.actor) \(r.detail)").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .frame(maxWidth: 900).frame(maxWidth: .infinity)
        .navigationTitle("操作日志")
        .task { await reload() }
        .refreshable { await reload() }
    }
    private func reload() async {
        if let loaded = await store.loadAudit() { rows = loaded; loadFailed = false }
        else if rows.isEmpty { loadFailed = true }
    }
}
struct ScheduleView: View {
    @EnvironmentObject var store: AdminStore
    @State private var text = ""
    @State private var date = Date().addingTimeInterval(3600)
    @State private var status = ""
    @State private var submitting = false
    @State private var pending: [ScheduledAnnouncement] = []
    @State private var loadFailed = false
    @State private var cancelTarget: ScheduledAnnouncement?
    private static let isoFrac: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()
    private static let isoPlain = ISO8601DateFormatter()
    private static let displayFmt: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f
    }()
    private func formatPublishAt(_ raw: String) -> String {
        guard let d = Self.isoFrac.date(from: raw) ?? Self.isoPlain.date(from: raw) else { return raw }
        return Self.displayFmt.string(from: d)
    }
    var body: some View {
        Form {
            Section {
                TextField("公告内容（留空为撤下公告）", text: $text, axis: .vertical)
                    .lineLimit(2...4)
                DatePicker("发布时间", selection: $date)
                Button(submitting ? "提交中…" : "添加定时") {
                    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.count > 200 { status = "内容不能超过 200 字" }
                    else if date <= Date() { status = "请选择未来的时间" }
                    else {
                        submitting = true
                        Task {
                            let ok = await store.scheduleAnnouncement(text: trimmed, at: date)
                            status = ok ? "已安排" : "保存失败，请重试"
                            if ok { text = "" }
                            await reload()
                            submitting = false
                        }
                    }
                }
                .disabled(submitting)
                if !status.isEmpty { Text(status).font(.caption).foregroundStyle(.secondary) }
            }
            if loadFailed {
                Section { Text("列表加载失败，下拉重试").foregroundStyle(.red).font(.caption) }
            }
            if !pending.isEmpty {
                Section("待发布") {
                    ForEach(pending) { row in
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(row.text.isEmpty ? "撤下公告" : row.text)
                                Text(formatPublishAt(row.publish_at)).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button("取消", role: .destructive) { cancelTarget = row }
                        }
                    }
                }
            }
        }
        .confirmationDialog("取消这条定时？", isPresented: Binding(
            get: { cancelTarget != nil },
            set: { if !$0 { cancelTarget = nil } }), titleVisibility: .visible) {
            Button("取消定时", role: .destructive) {
                if let row = cancelTarget {
                    Task {
                        if await store.cancelScheduledAnnouncement(id: row.id) {
                            pending.removeAll { $0.id == row.id }
                        } else { status = "取消失败" }
                    }
                }
                cancelTarget = nil
            }
            Button("保留", role: .cancel) { cancelTarget = nil }
        }
        .task { await reload() }
        .refreshable { await reload() }
        .frame(maxWidth: 900).frame(maxWidth: .infinity)
        .navigationTitle("定时公告")
    }
    private func reload() async {
        if let rows = await store.loadScheduledAnnouncements() { pending = rows; loadFailed = false }
        else if pending.isEmpty { loadFailed = true }
    }
}


struct StatCard: View {
    @Environment(\.colorScheme) var scheme
    let title: String; let value: String; let colors: [Color]
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(.subheadline).foregroundStyle(scheme == .dark ? Color(white:0.65) : Color(white:0.32))
            Text(value).font(.system(size: 30, weight: .bold, design: .rounded)).lineLimit(1).minimumScaleFactor(0.55).foregroundStyle(scheme == .dark ? .white : .black)
                .contentTransition(.numericText())
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(20)
        .background(LinearGradient(colors: scheme == .dark ? colors.map { $0.opacity(0.25) } : colors, startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 36))
        .shadow(color: .black.opacity(0.06), radius: 10, y: 4)
    }
}




struct TrashView: View {
    @EnvironmentObject var store: AdminStore
    @State private var files: [DriveFile] = []
    @State private var confirm = false
    @State private var loadFailed = false
    @State private var clearing = false
    @State private var loading = false
    var body: some View {
        List {
            if loadFailed { Text("回收站加载失败，下拉重试").foregroundStyle(.red) }
            if clearing { HStack { ProgressView(); Text("清空中…") } }
            if files.isEmpty && !loadFailed {
                Text(loading ? "加载中…" : "回收站是空的").foregroundStyle(.secondary)
            }
            ForEach(files) { f in
                VStack(alignment: .leading, spacing: 1) {
                    Text((f.name as NSString).lastPathComponent).lineLimit(1)
                    Text((f.name as NSString).deletingLastPathComponent)
                        .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
            }
        }
            .navigationTitle("回收站")
            .frame(maxWidth: 900).frame(maxWidth: .infinity)
            .toolbar { Button(clearing ? "清空中…" : "清空", role: .destructive) { confirm = true }.disabled(files.isEmpty || clearing) }
            .confirmationDialog("清空回收站？不可恢复。", isPresented: $confirm, titleVisibility: .visible) {
                Button("清空", role: .destructive) {
                    clearing = true
                    Task {
                        if let remaining = await store.clearTrash() { files = remaining; loadFailed = false }
                        else { loadFailed = true }
                        clearing = false
                    }
                }
                Button("取消", role: .cancel) {}
            }
            .task { await reload() }
            .refreshable { await reload() }
    }
    private func reload() async {
        loading = true
        if let loaded = await store.loadTrash() { files = loaded; loadFailed = false }
        else if files.isEmpty { loadFailed = true }  // 已有数据时重复加载失败不误报、不清空
        loading = false
    }
}


struct WeatherMapCard: View {
    @Environment(\.colorScheme) private var colorScheme
    @State private var temps: [Double]? = nil
    @State private var loadFailed = false
    @State private var loading = false
    @State private var updatedAt: Date?
    @State private var scale: CGFloat = 1
    @State private var lastScale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @State private var lastOffset: CGSize = .zero
    static let cities: [(Double, Double)] = [(64.84,-147.72),(61.22,-149.90),(62.45,-114.37),(64.18,-51.72),(49.28,-123.12),(51.05,-114.07),(43.65,-79.38),(45.50,-73.57),(47.61,-122.33),(37.77,-122.42),(34.05,-118.24),(39.74,-104.99),(41.88,-87.63),(40.71,-74.01),(33.75,-84.39),(29.76,-95.37),(25.76,-80.19),(19.43,-99.13),(21.16,-86.85),(4.71,-74.07),(-0.18,-78.47),(-12.05,-77.04),(-23.55,-46.63),(-22.91,-43.17),(-34.60,-58.38),(-33.45,-70.67),(-53.16,-70.91),(64.15,-21.94),(69.65,18.96),(59.91,10.75),(59.33,18.07),(60.17,24.94),(51.51,-0.13),(53.35,-6.26),(48.86,2.35),(52.52,13.41),(40.42,-3.70),(41.90,12.50),(37.98,23.73),(41.01,28.98),(55.76,37.62),(68.97,33.07),(33.59,-7.62),(30.04,31.24),(24.71,46.68),(25.20,55.27),(6.52,3.37),(9.03,38.74),(-1.29,36.82),(-26.20,28.05),(-33.92,18.42),(-18.91,47.52),(35.69,51.39),(24.86,67.00),(19.08,72.88),(28.61,77.21),(13.08,80.27),(23.81,90.41),(13.76,100.50),(1.35,103.82),(-6.21,106.85),(14.60,120.98),(22.32,114.17),(31.23,121.47),(39.90,116.40),(37.57,126.98),(35.68,139.69),(43.12,131.89),(62.03,129.73),(55.03,82.92),(56.84,60.65),(43.24,76.89),(-31.95,115.86),(-33.87,151.21),(-37.81,144.96),(-27.47,153.03),(-12.46,130.84),(-36.85,174.76),(-43.53,172.64),(21.31,-157.86)]
    static let rows: [String] = [
        "............................................#####.......................................................................",
        "..........................................#########.....................................................................",
        ".........................................###########.......................................####.........................",
        ".........................................###########.................................#######################............",
        "........##############...................###########..............####............###############################.......",
        "....##########################............#########..##.........######....#############################################.",
        "....############################..........#######..............####...#################################################.",
        ".....#####.######################..........###................#####...###############################################...",
        "...............###################............................####....############################################......",
        "................####################......................##...........##########################################.......",
        ".................#####################...................#.#.######...######################################...##.......",
        "..................#######################...................#########.#####################################.............",
        "...................#####################...................################################################.............",
        "...................##################......................######...#######################################.............",
        "...................#################.....................####...##..#######################################.............",
        "...................################......................###.....#...######################################.............",
        "...................################.........................###.......##..##########################..###.#.............",
        ".....................#############........................######...........#########################...#................",
        "......................###########........................##############.###.#########################...................",
        ".......................#####............................###############.####.#######################....................",
        ".......................#####...........................######################....##################.....................",
        ".........................###...........................#################.#######...###############......................",
        "..........................##..#.......................#########################.....#####..######.......................",
        "...........................####.......................###################.####......####....####........................",
        "..............................#.......................###################.###........##.....####........................",
        "................................#......................###################..#........#.......###........................",
        "..................................######................####################.................##.........................",
        "..................................########...............###################.................##.........................",
        "..................................########.....................############.............................................",
        ".................................##########....................############.................#...####....................",
        ".................................############..................###########...................##.###.##..##..............",
        ".................................##############................###########....................##........####............",
        "..................................##############...............##########..................................##...........",
        "..................................##############................#########...............................................",
        "...................................#############................#########..............................##...............",
        "...................................############.................#########.###........................#####.#............",
        "....................................###########.................#########..#........................#########...........",
        ".....................................##########.................########...#......................############..........",
        ".....................................########....................#######...#......................############..........",
        "....................................########.....................######...........................#############.........",
        "....................................#######......................######...........................#############.........",
        "....................................#######.......................####............................#############.........",
        "....................................#####..........................................................#.....#####..........",
        "....................................#####..................................................................##...........",
        "...................................####...............................................................................#.",
        "...................................####..............................................................................#..",
        "...................................###..............................................................................#...",
        "....................................##..................................................................................",
        "....................................#...................................................................................",
        "....................................#..................................................................................."
    ]
    /// v2.3.0 预计算缓存（对齐安卓 DOT_GEOMETRY）：1785 点的最近城市/渐淡只算一次，
    /// 捏合拖动每帧只查表上色，不再 1785×80 全量匹配。
    private struct Dot { let col: Int; let row: Int; let nearest: Int; let fade: Double }
    private static let dots: [Dot] = {
        let cols = rows.first?.count ?? 120
        var out: [Dot] = []
        for (ri, row) in rows.enumerated() {
            let lat = 84.0 - (Double(ri) + 0.5) * (142.0 / Double(rows.count))
            let rowFade = 1 - 0.45 * Double(ri) / Double(max(rows.count - 1, 1))
            for (ci, ch) in row.enumerated() where ch == "#" {
                let lon = -180.0 + (Double(ci) + 0.5) * (360.0 / Double(cols))
                var best = 0; var bestD = Double.greatestFiniteMagnitude
                for (i, city) in cities.enumerated() {
                    var dLon = abs(lon - city.1); if dLon > 180 { dLon = 360 - dLon }
                    let s = dLon * cos((lat + city.0) / 2 * Double.pi / 180)
                    let d = (lat - city.0) * (lat - city.0) + s * s
                    if d < bestD { bestD = d; best = i }
                }
                let colFade = 0.30 + 0.70 * Double(ci) / Double(max(cols - 1, 1))
                out.append(Dot(col: ci, row: ri, nearest: best, fade: colFade * rowFade))
            }
        }
        return out
    }()
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("全球实时气温").font(.headline)
            GeometryReader { geo in
                let mapW = geo.size.width
                let mapH = mapW * 50.0 / 120.0
                Canvas { ctx, size in
                    let cols = Self.rows.first?.count ?? 120
                    let cell = size.width / CGFloat(cols)
                    // 无实时数据时按行算模拟气温（50 行算一次，不逐点算）
                    let day = Double(Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1)
                    let decl = -23.44 * cos(2 * Double.pi * (day + 10) / 365)
                    var rowTemps: [Double] = []
                    for ri in 0..<Self.rows.count {
                        let lat: Double = 84.0 - (Double(ri) + 0.5) * (142.0 / Double(Self.rows.count))
                        rowTemps.append(32.0 - abs(lat - decl) * 0.70)
                    }
                    for dot in Self.dots {
                        let temp = (temps != nil && temps!.count == Self.cities.count)
                            ? temps![dot.nearest] : rowTemps[dot.row]
                        let heat = min(max((temp - 15) / 25, 0), 1)
                        // v2.3.3：旧版透明度太低（浅色 0.27×渐淡，左侧几乎看不见），
                        // 提高基数并设下限，深浅都看得清；点也放大一圈不糊成一片。
                        let alpha = min(max((colorScheme == .dark ? 0.70 : 0.66) * (0.50 + 0.50 * dot.fade) * (0.85 + 0.45 * heat), 0.42), 0.97)
                        let r = cell * 0.38 * (0.90 + 0.40 * heat)
                        let rect = CGRect(x: (CGFloat(dot.col) + 0.5) * cell - r,
                                          y: (CGFloat(dot.row) + 0.5) * cell - r,
                                          width: r * 2, height: r * 2)
                        ctx.fill(Path(ellipseIn: rect), with: .color(tempColor(temp).opacity(alpha)))
                    }
                }
                .frame(width: mapW, height: mapH)
                .scaleEffect(scale).offset(offset)
                .clipped()
                .contentShape(Rectangle())
                .gesture(
                    MagnifyGesture()
                        .onChanged { value in
                            scale = min(max(lastScale * value.magnification, 1), 4)
                            if scale <= 1 { offset = .zero; lastOffset = .zero }
                            else {
                                let maxX = (scale - 1) * mapW / 2
                                let maxY = (scale - 1) * mapH / 2
                                let clamped = CGSize(width: min(max(offset.width, -maxX), maxX),
                                                     height: min(max(offset.height, -maxY), maxY))
                                offset = clamped
                                lastOffset = clamped
                            }
                        }
                        .onEnded { _ in lastScale = scale; lastOffset = offset }
                        .simultaneously(with: DragGesture(minimumDistance: scale > 1 ? 8 : 10000)
                            .onChanged { value in
                                guard scale > 1 else { return }
                                let maxX = (scale - 1) * mapW / 2
                                let maxY = (scale - 1) * mapH / 2
                                offset = CGSize(
                                    width: min(max(lastOffset.width + value.translation.width, -maxX), maxX),
                                    height: min(max(lastOffset.height + value.translation.height, -maxY), maxY))
                            }
                            .onEnded { _ in lastOffset = offset })
                )
                .onTapGesture(count: 2) {
                    withAnimation(.easeInOut(duration: 0.25)) {
                        scale = 1; lastScale = 1; offset = .zero; lastOffset = .zero
                    }
                }
            }
            .aspectRatio(120.0/50.0, contentMode: .fit)
            HStack(spacing: 6) {
                Text("-10℃").font(.caption2).foregroundStyle(.secondary)
                LinearGradient(colors: [-10, 0, 10, 20, 28, 36].map { tempColor(Double($0)) },
                               startPoint: .leading, endPoint: .trailing)
                    .frame(height: 6).clipShape(Capsule())
                Text("36℃").font(.caption2).foregroundStyle(.secondary)
            }
            HStack {
                if loading { ProgressView().controlSize(.small) }
                Text(temps != nil ? (updatedAt.map { "\(Self.timeText($0)) 更新" } ?? "实时气温")
                     : loadFailed ? "加载失败"
                     : "加载中…")
                    .font(.caption).foregroundStyle(loadFailed && temps == nil ? Color.red : Color.secondary)
                if loadFailed && temps == nil {
                    Button("重试") { Task { await load() } }.font(.caption)
                }
            }
        }
        .padding(20).frame(maxWidth: .infinity, alignment: .leading)
        .background(colorScheme == .dark ? Color(white: 0.07) : Color.white,
                    in: RoundedRectangle(cornerRadius: 36))
        .overlay(RoundedRectangle(cornerRadius: 36)
            .strokeBorder(Color.primary.opacity(0.08)))
        .task { if temps == nil { await load() } }
    }
    private static let tempStops: [(Double, (Double, Double, Double))] = [
        (-30,(0.11,0.31,0.85)),(-15,(0.23,0.51,0.96)),(0,(0.22,0.74,0.97)),
        (10,(0.18,0.83,0.75)),(20,(0.98,0.80,0.08)),(28,(0.98,0.57,0.24)),
        (36,(0.94,0.27,0.27)),(45,(0.73,0.11,0.11))]
    func tempColor(_ temp: Double) -> Color {
        let stops = Self.tempStops
        if temp <= stops[0].0 { let c = stops[0].1; return Color(red: c.0, green: c.1, blue: c.2) }
        if temp >= stops.last!.0 { let c = stops.last!.1; return Color(red: c.0, green: c.1, blue: c.2) }
        for i in 0..<(stops.count - 1) where temp >= stops[i].0 && temp <= stops[i+1].0 {
            let f = (temp - stops[i].0) / (stops[i+1].0 - stops[i].0)
            let a = stops[i].1, b = stops[i+1].1
            return Color(red: a.0 + (b.0-a.0)*f, green: a.1 + (b.1-a.1)*f, blue: a.2 + (b.2-a.2)*f)
        }
        return .red
    }
    private static let clockFmt: DateFormatter = {
        let f = DateFormatter(); f.dateFormat = "HH:mm"; return f
    }()
    static func timeText(_ d: Date) -> String {
        Self.clockFmt.string(from: d)
    }
    func load() async {
        loading = true; loadFailed = false
        defer { loading = false }
        let lats = Self.cities.map { String($0.0) }.joined(separator: ",")
        let lons = Self.cities.map { String($0.1) }.joined(separator: ",")
        guard let url = URL(string: "https://api.open-meteo.com/v1/forecast?latitude=\(lats)&longitude=\(lons)&current=temperature_2m") else { loadFailed = true; return }
        var weatherReq = URLRequest(url: url); weatherReq.timeoutInterval = 15
        guard let (data, resp) = try? await URLSession.shared.data(for: weatherReq),
              (200..<300).contains((resp as? HTTPURLResponse)?.statusCode ?? 0),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            loadFailed = true; return
        }
        // 单个城市缺数据不整图失败：缺的用已拿到城市的平均值补，半数以上失败才算失败
        var values: [Double?] = Array(repeating: nil, count: Self.cities.count)
        for (i, item) in arr.prefix(Self.cities.count).enumerated() {
            if let cur = item["current"] as? [String: Any],
               let v = (cur["temperature_2m"] as? NSNumber)?.doubleValue {
                values[i] = v
            }
        }
        let got = values.compactMap { $0 }
        guard got.count >= Self.cities.count / 2 else { loadFailed = true; return }
        let avg = got.reduce(0, +) / Double(got.count)
        temps = values.map { $0 ?? avg }
        updatedAt = Date()
    }
}


struct IdentifiableURL: Identifiable { let url: URL; var id: String { url.absoluteString } }
struct SafariSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> SFSafariViewController { SFSafariViewController(url: url) }
    func updateUIViewController(_ vc: SFSafariViewController, context: Context) {}
}
