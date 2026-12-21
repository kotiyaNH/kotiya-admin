import SwiftUI
import LocalAuthentication
import UIKit

/// v2.2.1：长按图标快捷方式（留言/网盘/在线预览）真跳转。
/// 冷启动走 launchOptions，热启动走 performActionFor。
final class ShortcutDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        if let item = launchOptions?[.shortcutItem] as? UIApplicationShortcutItem {
            save(item)
        }
        return true
    }
    func application(_ application: UIApplication,
                     performActionFor shortcutItem: UIApplicationShortcutItem,
                     completionHandler: @escaping (Bool) -> Void) {
        save(shortcutItem)
        completionHandler(true)
    }
    private func save(_ item: UIApplicationShortcutItem) {
        UserDefaults.standard.set(item.type, forKey: "pendingShortcut")
        NotificationCenter.default.post(name: .kotiyaShortcut, object: nil)
    }
}

@main
struct KotiyaAdminApp: App {
    @UIApplicationDelegateAdaptor(ShortcutDelegate.self) var shortcutDelegate
    @StateObject private var store = AdminStore()
    @AppStorage("faceIDLock") private var faceIDLock = false
    @State private var unlocked = false
    @State private var lockMessage = ""
    @Environment(\.scenePhase) private var scenePhase
    var body: some Scene {
        WindowGroup {
            Group {
                if faceIDLock && !unlocked {
                    VStack(spacing: 16) {
                        Image(systemName: "faceid").font(.system(size: 56)).foregroundStyle(Color(red: 1, green: 0.54, blue: 0.54))
                        Text("kotiya 管理后台已锁定")
                        if !lockMessage.isEmpty {
                            Text(lockMessage).font(.caption).multilineTextAlignment(.center)
                        }
                        Button("面容解锁") { unlock() }.buttonStyle(.borderedProminent)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color(red: 0.14, green: 0.14, blue: 0.15))
                    .foregroundStyle(.white)
                    .onAppear { unlock() }
                } else {
                    ContentView().environmentObject(store)
                }
            }
            .tint(Color(red: 0.85, green: 0.25, blue: 0.30))
            // 切后台/非活跃即重新上锁，回前台要再过面容
            .onChange(of: scenePhase) { _, phase in
                // 只在真进后台时上锁，面容弹窗的 inactive 不打架
                if phase == .background { unlocked = false }
            }
        }
    }
    func unlock() {
        let ctx = LAContext()
        var err: NSError?
        if ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: &err) {
            ctx.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "解锁 kotiya 管理后台") { ok, _ in
                DispatchQueue.main.async { unlocked = ok }
            }
        } else {
            // 面容不可用保持锁定，不静默放行
            unlocked = false
            lockMessage = "面容不可用，去系统设置恢复面容/密码后再解锁。"
        }
    }
}
