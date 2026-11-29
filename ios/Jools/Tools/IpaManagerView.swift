import SwiftUI
import UIKit
import UniformTypeIdentifiers
import PhotosUI

struct IpaManagerView: View {
    @ObservedObject var prefs: AppPreferences
    @ObservedObject private var manager = IpaManager.shared

    @State private var selectedTab: Int = 0
    @State private var showIpaImporter = false
    @State private var showP12Importer = false
    @State private var showProfileImporter = false
    @State private var showCertZipImporter = false

    @State private var pendingP12URL: URL?
    @State private var showP12PasswordAlert = false
    @State private var p12Password = ""
    @State private var p12Alias = ""

    @State private var signingTarget: IpaPackageItem?
    @State private var selectedCertId: String = ""
    @State private var selectedProfileId: String = ""
    @State private var editAppName = ""
    @State private var editBundleId = ""
    @State private var editVersion = ""
    @State private var selectedIconPickerItem: PhotosPickerItem?
    @State private var customIconImage: UIImage?
    @State private var installAfterSign: Bool = true

    @State private var showAddCertModal = false
    @State private var pendingCertRemark = ""
    @State private var attachingBundleId: String? = nil
    @State private var selectedCertBundle: CertBundleItem? = nil

    @State private var shareFileURL: URL?
    @State private var installGuideItem: IpaPackageItem?
    @State private var toastMsg: String?

    var body: some View {
        mainContent
            .joolsPageBackground(prefs)
            .navigationTitle("IPA 管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbarMenu }
            .modifier(
                IpaImportersModifier(
                    manager: manager,
                    showIpaImporter: $showIpaImporter,
                    showP12Importer: $showP12Importer,
                    showProfileImporter: $showProfileImporter,
                    showCertZipImporter: $showCertZipImporter,
                    pendingP12URL: $pendingP12URL,
                    p12Password: $p12Password,
                    p12Alias: $p12Alias,
                    pendingCertRemark: $pendingCertRemark,
                    attachingBundleId: $attachingBundleId,
                    showP12PasswordAlert: $showP12PasswordAlert,
                    selectedTab: $selectedTab,
                    toastMsg: $toastMsg
                )
            )
            .sheet(item: $signingTarget) { target in
                signingConfigSheet(for: target)
            }
            .sheet(item: $selectedCertBundle) { bundle in
                certBundleDetailSheet(bundleId: bundle.id)
            }
            .fullScreenCover(isPresented: $showAddCertModal) {
                addCertModalView
            }
            .alert("安装已签名 IPA", isPresented: Binding(
                get: { installGuideItem != nil },
                set: { if !$0 { installGuideItem = nil } }
            ), presenting: installGuideItem) { item in
                Button("分享 / 用其他应用安装") {
                    let url = manager.fileURL(for: item)
                    installGuideItem = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        shareFileURL = url
                    }
                }
                Button("尝试本地 itms-services") {
                    installGuideItem = nil
                    triggerFallbackItmsInstall(for: item)
                }
                Button("取消", role: .cancel) {
                    installGuideItem = nil
                }
            } message: { _ in
                Text("iOS 系统原生 itms-services 协议强制要求受信任的公网 HTTPS 证书，本地 127.0.0.1 HTTP 服务会被系统拦截并提示「无法连接 127.0.0.1」。请直接通过「分享 / 用其他应用安装」发送到巨魔、轻松签、AltStore 或隔空投送安装。")
            }
            .sheet(isPresented: shareSheetBinding) {
                if let url = shareFileURL {
                    IpaShareSheet(items: [url])
                }
            }
            .alert(toastMsg ?? "", isPresented: toastAlertBinding) {
                Button("确定", role: .cancel) {}
            }
    }

    private var shareSheetBinding: Binding<Bool> {
        Binding(get: { shareFileURL != nil }, set: { if !$0 { shareFileURL = nil } })
    }

    private var toastAlertBinding: Binding<Bool> {
        Binding(get: { toastMsg != nil }, set: { if !$0 { toastMsg = nil } })
    }

    private var mainContent: some View {
        VStack(spacing: 0) {
            Picker("IPA 分类", selection: $selectedTab) {
                Text("未签名 (\(manager.unsignedIpas.count))").tag(0)
                Text("已签名 (\(manager.signedIpas.count))").tag(1)
                Text("证书 (\(manager.certs.count))").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.vertical, 10)

            if manager.isSigning {
                HStack(spacing: 10) {
                    ProgressView()
                    Text(manager.signingProgressText)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(.accentColor)
                }
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity)
                .background(Color.accentColor.opacity(0.08))
            }

            TabView(selection: $selectedTab) {
                unsignedListView.tag(0)
                signedListView.tag(1)
                certsAndProfilesView.tag(2)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
    }

    @ToolbarContentBuilder
    private var toolbarMenu: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            Menu {
                Button {
                    showIpaImporter = true
                } label: {
                    Label("导入未签名 IPA", systemImage: "doc.badge.plus")
                }
                Button {
                    attachingBundleId = nil
                    pendingCertRemark = ""
                    showAddCertModal = true
                } label: {
                    Label("添加证书", systemImage: "checkmark.seal.fill")
                }
            } label: {
                Image(systemName: "plus.circle.fill")
                    .font(.system(size: 19))
            }
        }
    }

    // MARK: - Unsigned Tab
    private var unsignedListView: some View {
        ScrollView {
            VStack(spacing: 12) {
                if manager.unsignedIpas.isEmpty {
                    emptyStateCard(
                        icon: "tray.and.arrow.down.fill",
                        title: "暂无未签名 IPA",
                        subtitle: "点击右上角 + 导入 .ipa 文件，然后选择 P12 证书进行本地签名",
                        buttonTitle: "导入 IPA"
                    ) {
                        showIpaImporter = true
                    }
                } else {
                    ForEach(manager.unsignedIpas) { item in
                        ipaCard(item: item) {
                            unsignedActions(for: item)
                        }
                    }
                }
            }
            .padding(16)
        }
    }

    private func unsignedActions(for item: IpaPackageItem) -> some View {
        HStack(spacing: 8) {
            Button {
                prepareSigning(item)
            } label: {
                Text("签名")
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(Color.accentColor)
                    .foregroundColor(.white)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)

            Button {
                shareFileURL = manager.fileURL(for: item)
            } label: {
                Image(systemName: "square.and.arrow.up")
                    .font(.system(size: 14, weight: .semibold))
                    .frame(width: 32, height: 32)
                    .background(Color.primary.opacity(0.06))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)

            Button(role: .destructive) {
                manager.deleteIpa(item)
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 14))
                    .foregroundColor(.red)
                    .frame(width: 32, height: 32)
                    .background(Color.red.opacity(0.08))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - Signed Tab
    private var signedListView: some View {
        ScrollView {
            VStack(spacing: 12) {
                if manager.signedIpas.isEmpty {
                    emptyStateCard(
                        icon: "checkmark.seal.fill",
                        title: "暂无已签名 IPA",
                        subtitle: "签名完成的 IPA 会单独存放在这里，可随时安装或导出",
                        buttonTitle: "去未签名列表"
                    ) {
                        selectedTab = 0
                    }
                } else {
                    ForEach(manager.signedIpas) { item in
                        ipaCard(item: item) {
                            signedActions(for: item)
                        }
                    }
                }
            }
            .padding(16)
        }
    }

    private func triggerSystemInstall(for item: IpaPackageItem) {
        let ipaURL = manager.fileURL(for: item)
        if let trollCheck = URL(string: "apple-magnifier://"), UIApplication.shared.canOpenURL(trollCheck) {
            do {
                let trollURL = try LocalIpaInstallServer.shared.startAndBuildTrollStoreURL(ipaURL: ipaURL)
                UIApplication.shared.open(trollURL) { ok in
                    if !ok {
                        installGuideItem = item
                    }
                }
                return
            } catch {
                toastMsg = "启动巨魔安装失败：\(error.localizedDescription)"
                return
            }
        }
        installGuideItem = item
    }

    private func triggerFallbackItmsInstall(for item: IpaPackageItem) {
        let ipaURL = manager.fileURL(for: item)
        do {
            let itmsURL = try LocalIpaInstallServer.shared.startAndBuildItmsURL(for: item, ipaURL: ipaURL)
            UIApplication.shared.open(itmsURL) { ok in
                if !ok {
                    toastMsg = "无法调起系统安装程序，请使用「分享/用其他应用安装」"
                }
            }
        } catch {
            toastMsg = "启动安装失败：\(error.localizedDescription)"
        }
    }

    private func signedActions(for item: IpaPackageItem) -> some View {
        HStack(spacing: 8) {
            Button {
                triggerSystemInstall(for: item)
            } label: {
                Text("安装")
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(Color(red: 0.12, green: 0.65, blue: 0.36))
                    .foregroundColor(.white)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)

            Button {
                shareFileURL = manager.fileURL(for: item)
            } label: {
                Text("导出")
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(Color.accentColor)
                    .foregroundColor(.white)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)

            Button(role: .destructive) {
                manager.deleteIpa(item)
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 14))
                    .foregroundColor(.red)
                    .frame(width: 32, height: 32)
                    .background(Color.red.opacity(0.08))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - Certs & Profiles Unified Tab
    private var certsAndProfilesView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 12) {
                    Text("证书列表 (\(manager.certBundles.count))")
                        .font(.system(size: 15, weight: .bold))
                    Spacer()
                    Button {
                        attachingBundleId = nil
                        pendingCertRemark = ""
                        showAddCertModal = true
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "plus")
                            Text("添加")
                        }
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.accentColor.opacity(0.14))
                        .foregroundColor(.accentColor)
                        .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if manager.certBundles.isEmpty {
                    emptyStateCard(
                        icon: "checkmark.seal",
                        title: "暂无签名证书",
                        subtitle: "点击右上角「添加」，可输入备注名称并导入 ZIP、P12 或描述文件",
                        buttonTitle: "添加证书"
                    ) {
                        attachingBundleId = nil
                        pendingCertRemark = ""
                        showAddCertModal = true
                    }
                } else {
                    ForEach(manager.certBundles) { bundle in
                        certBundleRow(bundle)
                    }
                }
            }
            .padding(16)
        }
    }

    private func certBundleRow(_ bundle: CertBundleItem) -> some View {
        let cert = manager.cert(for: bundle)
        let prof = manager.profile(for: bundle)
        let dates = manager.effectiveDates(for: bundle)
        let isExpired = dates.expiresAt.map { $0 < Date().timeIntervalSince1970 } ?? false

        return Button {
            selectedCertBundle = bundle
        } label: {
            HStack(spacing: 12) {
                Image(systemName: (cert != nil && prof != nil) ? "checkmark.seal.fill" : (cert != nil ? "key.fill" : "doc.text.fill"))
                    .font(.system(size: 18))
                    .foregroundColor(.white)
                    .frame(width: 42, height: 42)
                    .background((cert != nil ? Color.orange : Color.blue).gradient)
                    .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(manager.effectiveRemarkName(for: bundle))
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(.primary)
                            .lineLimit(1)

                        if isExpired {
                            Text("已过期")
                                .font(.system(size: 10, weight: .semibold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color.red.opacity(0.14))
                                .foregroundColor(.red)
                                .clipShape(Capsule())
                        }
                    }

                    HStack(spacing: 6) {
                        Text(cert != nil ? "P12 ✓" : "缺 P12")
                            .font(.system(size: 10.5, weight: .medium))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background((cert != nil ? Color.green : Color.secondary).opacity(0.12))
                            .foregroundColor(cert != nil ? Color(red: 0.12, green: 0.65, blue: 0.36) : .secondary)
                            .clipShape(Capsule())

                        Text(prof != nil ? "描述文件 ✓" : "缺描述文件")
                            .font(.system(size: 10.5, weight: .medium))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background((prof != nil ? Color.blue : Color.secondary).opacity(0.12))
                            .foregroundColor(prof != nil ? .blue : .secondary)
                            .clipShape(Capsule())
                    }

                    Text("颁发: \(formatShortDate(dates.issuedAt))  ·  到期: \(formatShortDate(dates.expiresAt))")
                        .font(.system(size: 11.5))
                        .foregroundColor(isExpired ? .red : .secondary)
                        .lineLimit(1)
                }

                Spacer()

                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(.secondary)
            }
            .padding(14)
            .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
        }
        .buttonStyle(.plain)
    }

    private func formatShortDate(_ ts: TimeInterval?) -> String {
        guard let ts else { return "--" }
        let df = DateFormatter()
        df.dateFormat = "yyyy-MM-dd"
        return df.string(from: Date(timeIntervalSince1970: ts))
    }

    private var addCertModalView: some View {
        ZStack {
            Color.black.opacity(0.38)
                .ignoresSafeArea()
                .onTapGesture { showAddCertModal = false }

            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("添加证书")
                        .font(.system(size: 17, weight: .bold))
                    Spacer()
                    Button {
                        showAddCertModal = false
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 20))
                            .foregroundColor(.secondary)
                    }
                    .buttonStyle(.plain)
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("证书备注名称")
                        .font(.system(size: 12.5, weight: .medium))
                        .foregroundColor(.secondary)
                    TextField("请输入证书备注名称（可选）", text: $pendingCertRemark)
                        .textFieldStyle(.plain)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(Color(uiColor: .tertiarySystemFill))
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                }

                VStack(spacing: 9) {
                    Button {
                        attachingBundleId = nil
                        showAddCertModal = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.18) {
                            showCertZipImporter = true
                        }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "doc.zipper")
                                .font(.system(size: 16, weight: .semibold))
                            Text("导入 ZIP")
                                .font(.system(size: 14.5, weight: .semibold))
                            Spacer()
                            Text("自动关联 P12 + 描述文件")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                        .background(Color.accentColor.opacity(0.12))
                        .foregroundColor(.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)

                    Button {
                        attachingBundleId = nil
                        showAddCertModal = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.18) {
                            showP12Importer = true
                        }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "key.fill")
                                .font(.system(size: 16, weight: .semibold))
                            Text("导入 P12")
                                .font(.system(size: 14.5, weight: .semibold))
                            Spacer()
                            Text(".p12 签名证书")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                        .background(Color.orange.opacity(0.12))
                        .foregroundColor(.orange)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)

                    Button {
                        attachingBundleId = nil
                        showAddCertModal = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.18) {
                            showProfileImporter = true
                        }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "doc.text.fill")
                                .font(.system(size: 16, weight: .semibold))
                            Text("导入描述文件")
                                .font(.system(size: 14.5, weight: .semibold))
                            Spacer()
                            Text(".mobileprovision")
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                        .background(Color.blue.opacity(0.12))
                        .foregroundColor(.blue)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(18)
            .frame(maxWidth: 330)
            .background(Color(uiColor: .secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .shadow(color: .black.opacity(0.22), radius: 20, y: 8)
            .padding(.horizontal, 24)
        }
        .presentationBackground(.clear)
    }

    @ViewBuilder
    private func certBundleDetailSheet(bundleId: String) -> some View {
        if let bundle = manager.certBundles.first(where: { $0.id == bundleId }) {
            let cert = manager.cert(for: bundle)
            let prof = manager.profile(for: bundle)
            let dates = manager.effectiveDates(for: bundle)
            NavigationStack {
                List {
                    Section("证书概览") {
                        LabeledContent("备注名称", value: manager.effectiveRemarkName(for: bundle))
                        LabeledContent("颁发日期", value: formatShortDate(dates.issuedAt))
                        LabeledContent("到期日期", value: formatShortDate(dates.expiresAt))
                    }

                    Section("P12 证书文件") {
                        if let cert {
                            LabeledContent("证书名称", value: cert.commonName)
                            LabeledContent("文件名", value: cert.fileName)
                            LabeledContent("颁发日期", value: formatShortDate(cert.issuedAt))
                            LabeledContent("到期日期", value: formatShortDate(cert.expiresAt))
                        } else {
                            Text("尚未关联 P12 证书")
                                .foregroundColor(.secondary)
                        }
                        Button(cert == nil ? "导入 P12 证书" : "更换 P12 证书") {
                            attachingBundleId = bundle.id
                            pendingCertRemark = manager.effectiveRemarkName(for: bundle)
                            selectedCertBundle = nil
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                                showP12Importer = true
                            }
                        }
                    }

                    Section("描述文件 (.mobileprovision)") {
                        if let prof {
                            LabeledContent("名称", value: prof.name)
                            LabeledContent("类型", value: prof.profileType)
                            LabeledContent("App ID", value: prof.appId)
                            if !prof.teamName.isEmpty {
                                LabeledContent("团队", value: "\(prof.teamName) (\(prof.teamId))")
                            }
                            LabeledContent("设备数", value: "\(prof.deviceCount)")
                            LabeledContent("颁发日期", value: formatShortDate(prof.issuedAt))
                            LabeledContent("到期日期", value: formatShortDate(prof.expiresAt))
                        } else {
                            Text("尚未关联描述文件")
                                .foregroundColor(.secondary)
                        }
                        Button(prof == nil ? "导入描述文件" : "更换描述文件") {
                            attachingBundleId = bundle.id
                            pendingCertRemark = manager.effectiveRemarkName(for: bundle)
                            selectedCertBundle = nil
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                                showProfileImporter = true
                            }
                        }
                    }

                    Section {
                        Button("删除此证书", role: .destructive) {
                            selectedCertBundle = nil
                            manager.deleteCertBundle(bundle)
                        }
                    }
                }
                .navigationTitle("证书详情")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("完成") { selectedCertBundle = nil }
                    }
                }
            }
        }
    }

    // MARK: - Signing Sheet
    private func prepareSigning(_ item: IpaPackageItem) {
        if manager.certs.isEmpty {
            toastMsg = "请先在「证书」页导入 P12 证书后再签名"
            selectedTab = 2
            return
        }
        selectedCertId = manager.certs.first?.id ?? ""
        selectedProfileId = manager.profiles.first?.id ?? ""
        editAppName = item.appName
        editBundleId = item.bundleId
        editVersion = item.version
        selectedIconPickerItem = nil
        customIconImage = nil
        signingTarget = item
    }

    private func signingConfigSheet(for item: IpaPackageItem) -> some View {
        NavigationStack {
            Form {
                Section("签名证书与描述文件") {
                    Picker("P12 证书", selection: $selectedCertId) {
                        ForEach(manager.certs) { cert in
                            Text(cert.name).tag(cert.id)
                        }
                    }
                    Picker("描述文件", selection: $selectedProfileId) {
                        Text("不嵌入描述文件").tag("")
                        ForEach(manager.profiles) { prof in
                            Text(prof.name).tag(prof.id)
                        }
                    }
                }

                Section("应用信息与图标（可自定义）") {
                    HStack(spacing: 12) {
                        if let customIconImage {
                            Image(uiImage: customIconImage)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 44, height: 44)
                                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        } else {
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(Color.accentColor.opacity(0.15))
                                .frame(width: 44, height: 44)
                                .overlay(
                                    Image(systemName: "app.fill")
                                        .foregroundColor(.accentColor)
                                )
                        }
                        PhotosPicker(selection: $selectedIconPickerItem, matching: .images) {
                            Text(customIconImage == nil ? "更换应用图标" : "重新选择图标")
                                .lineLimit(1)
                        }
                        Spacer()
                        if customIconImage != nil {
                            Button("恢复默认") {
                                customIconImage = nil
                                selectedIconPickerItem = nil
                            }
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                        }
                    }
                    .onChange(of: selectedIconPickerItem) { _, newItem in
                        guard let newItem else { return }
                        Task {
                            if let data = try? await newItem.loadTransferable(type: Data.self),
                               let uiImg = UIImage(data: data) {
                                customIconImage = uiImg
                            }
                        }
                    }

                    TextField("应用名称", text: $editAppName)
                    TextField("Bundle ID", text: $editBundleId)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                    TextField("应用版本号", text: $editVersion)
                }

                Section("签名选项") {
                    Toggle("签名后立即安装 / 导出", isOn: $installAfterSign)
                }

                Section {
                    Button {
                        guard let cert = manager.certs.first(where: { $0.id == selectedCertId }) else { return }
                        let prof = manager.profiles.first(where: { $0.id == selectedProfileId })
                        let iconPng = customIconImage.flatMap { Self.resizedPngData($0, size: 180) }
                        let shouldInstall = installAfterSign
                        signingTarget = nil
                        Task {
                            do {
                                let signed = try await manager.signIpa(
                                    sourceItem: item,
                                    cert: cert,
                                    profile: prof,
                                    newAppName: editAppName,
                                    newBundleId: editBundleId,
                                    newVersion: editVersion,
                                    newIconPngData: iconPng
                                )
                                selectedTab = 1
                                toastMsg = "签名成功！「\(signed.appName)」已保存到已签名列表"
                                if shouldInstall {
                                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) {
                                        triggerSystemInstall(for: signed)
                                    }
                                }
                            } catch {
                                toastMsg = "签名失败：\(error.localizedDescription)"
                            }
                        }
                    } label: {
                        Text("确认签名")
                            .font(.system(size: 16, weight: .semibold))
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                }
            }
            .navigationTitle("IPA 签名配置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { signingTarget = nil }
                }
            }
        }
    }

    // MARK: - Cards
    private func ipaCard<Actions: View>(item: IpaPackageItem, @ViewBuilder actions: () -> Actions) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                ZStack {
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(
                            LinearGradient(
                                colors: item.isSigned
                                    ? [Color(red: 0.18, green: 0.74, blue: 0.45), Color(red: 0.08, green: 0.52, blue: 0.30)]
                                    : [Color(red: 0.22, green: 0.56, blue: 0.96), Color(red: 0.08, green: 0.36, blue: 0.84)],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .frame(width: 48, height: 48)
                    Image(systemName: item.isSigned ? "checkmark.seal.fill" : "shippingbox.fill")
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundColor(.white)
                }

                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text(item.appName)
                            .font(.system(size: 15.5, weight: .bold))
                            .lineLimit(1)
                        Text("v\(item.version)")
                            .font(.system(size: 11, weight: .semibold))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Color.accentColor.opacity(0.12))
                            .foregroundColor(.accentColor)
                            .clipShape(Capsule())
                    }
                    Text(item.bundleId)
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                    HStack(spacing: 8) {
                        Text(IpaManager.formatBytes(item.fileSize))
                        if let cert = item.signedCertName {
                            Text("· 证书: \(cert)")
                                .foregroundColor(Color(red: 0.12, green: 0.65, blue: 0.36))
                        }
                    }
                    .font(.system(size: 11))
                    .foregroundColor(.secondary)
                }
                Spacer()
            }

            Divider().opacity(0.45)

            HStack {
                Text(formatDate(item.importedAt))
                    .font(.system(size: 11))
                    .foregroundColor(.secondary)
                Spacer()
                actions()
            }
        }
        .padding(14)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 20)
    }

    private func emptyStateCard(icon: String, title: String, subtitle: String, buttonTitle: String, action: @escaping () -> Void) -> some View {
        VStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 38))
                .foregroundColor(.accentColor.opacity(0.85))
            Text(title).font(.system(size: 16, weight: .bold))
            Text(subtitle)
                .font(.system(size: 12.5))
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
            Button(buttonTitle, action: action)
                .buttonStyle(.borderedProminent)
                .padding(.top, 4)
        }
        .frame(maxWidth: .infinity)
        .padding(28)
        .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 22)
    }


    private static func resizedPngData(_ image: UIImage, size: CGFloat) -> Data? {
        let targetSize = CGSize(width: size, height: size)
        let renderer = UIGraphicsImageRenderer(size: targetSize)
        let img = renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: targetSize))
        }
        return img.pngData()
    }

    private func formatDate(_ ts: TimeInterval) -> String {
        let f = DateFormatter()
        f.timeZone = TimeZone.current
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f.string(from: Date(timeIntervalSince1970: ts))
    }
}

private struct IpaImportersModifier: ViewModifier {
    let manager: IpaManager
    @Binding var showIpaImporter: Bool
    @Binding var showP12Importer: Bool
    @Binding var showProfileImporter: Bool
    @Binding var showCertZipImporter: Bool
    @Binding var pendingP12URL: URL?
    @Binding var p12Password: String
    @Binding var p12Alias: String
    @Binding var pendingCertRemark: String
    @Binding var attachingBundleId: String?
    @Binding var showP12PasswordAlert: Bool
    @Binding var selectedTab: Int
    @Binding var toastMsg: String?

    private func handleZipImport(_ url: URL) {
        do {
            let res = try manager.importCertZip(from: url)
            selectedTab = 2
            let remark = pendingCertRemark.trimmingCharacters(in: .whitespacesAndNewlines)
            let firstCert = res.importedCerts.first
            let firstProf = res.importedProfiles.first
            if firstCert != nil || firstProf != nil {
                let bundle = manager.upsertCertBundle(
                    remarkName: remark,
                    cert: firstCert,
                    profile: firstProf,
                    attachToBundleId: attachingBundleId
                )
                attachingBundleId = bundle.id
            }
            if let firstP12 = res.pendingP12TempURLs.first {
                pendingP12URL = firstP12
                p12Password = ""
                let rawName = firstP12.deletingPathExtension().lastPathComponent
                let cleaned = rawName.replacingOccurrences(
                    of: "^jools_p12_[0-9A-Fa-f-]+_",
                    with: "",
                    options: .regularExpression
                )
                p12Alias = remark.isEmpty ? cleaned : remark
                showP12PasswordAlert = true
            } else {
                attachingBundleId = nil
                pendingCertRemark = ""
                toastMsg = "已导入证书（含 \(res.importedCerts.count) 个 P12、\(res.importedProfiles.count) 个描述文件）"
            }
        } catch {
            toastMsg = "导入失败：\(error.localizedDescription)"
        }
    }

    private enum ActiveImportKind: String, Identifiable {
        case ipa, certZip, p12, profile
        var id: String { rawValue }
    }

    private var activeImportBinding: Binding<ActiveImportKind?> {
        Binding(
            get: {
                if showIpaImporter { return .ipa }
                if showCertZipImporter { return .certZip }
                if showP12Importer { return .p12 }
                if showProfileImporter { return .profile }
                return nil
            },
            set: { next in
                if next == nil {
                    showIpaImporter = false
                    showCertZipImporter = false
                    showP12Importer = false
                    showProfileImporter = false
                }
            }
        )
    }

    private func handlePickedFile(_ url: URL, kind: ActiveImportKind) {
        switch kind {
        case .ipa:
            do {
                let item = try manager.importIpa(from: url, asSigned: false)
                selectedTab = 0
                toastMsg = "已导入「\(item.appName)」到未签名列表"
            } catch {
                toastMsg = "导入失败：\(error.localizedDescription)"
            }
        case .certZip:
            handleZipImport(url)
        case .p12:
            if url.pathExtension.lowercased() == "zip" {
                handleZipImport(url)
            } else {
                pendingP12URL = url
                p12Password = ""
                let remark = pendingCertRemark.trimmingCharacters(in: .whitespacesAndNewlines)
                p12Alias = remark.isEmpty ? url.deletingPathExtension().lastPathComponent : remark
                showP12PasswordAlert = true
            }
        case .profile:
            do {
                let prof = try manager.importProfile(from: url)
                let remark = pendingCertRemark.trimmingCharacters(in: .whitespacesAndNewlines)
                _ = manager.upsertCertBundle(
                    remarkName: remark,
                    profile: prof,
                    attachToBundleId: attachingBundleId
                )
                attachingBundleId = nil
                pendingCertRemark = ""
                selectedTab = 2
                toastMsg = "已导入描述文件「\(prof.name)」"
            } catch {
                toastMsg = "导入失败：\(error.localizedDescription)"
            }
        }
    }

    func body(content: Content) -> some View {
        content
            .sheet(item: activeImportBinding) { kind in
                IpaDocumentPickerView { url in
                    showIpaImporter = false
                    showCertZipImporter = false
                    showP12Importer = false
                    showProfileImporter = false
                    if let url {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                            handlePickedFile(url, kind: kind)
                        }
                    }
                }
                .ignoresSafeArea()
            }
            .alert("导入 P12 证书", isPresented: $showP12PasswordAlert) {
                TextField("证书备注名称", text: $p12Alias)
                SecureField("P12 密码（无密码可留空）", text: $p12Password)
                Button("验证并导入") {
                    if let url = pendingP12URL {
                        do {
                            let cert = try manager.importP12(from: url, password: p12Password, customName: p12Alias)
                            let remark = pendingCertRemark.trimmingCharacters(in: .whitespacesAndNewlines)
                            _ = manager.upsertCertBundle(
                                remarkName: remark.isEmpty ? p12Alias : remark,
                                cert: cert,
                                attachToBundleId: attachingBundleId
                            )
                            attachingBundleId = nil
                            pendingCertRemark = ""
                            selectedTab = 2
                            toastMsg = "证书「\(cert.name)」验证通过并已保存"
                        } catch {
                            toastMsg = error.localizedDescription
                        }
                    }
                }
                Button("取消", role: .cancel) {}
            }
    }
}

private struct IpaShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}


private struct IpaDocumentPickerView: UIViewControllerRepresentable {
    let onPick: (URL?) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onPick: onPick)
    }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.item], asCopy: true)
        picker.allowsMultipleSelection = false
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIDocumentPickerViewController, context: Context) {}

    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        let onPick: (URL?) -> Void
        init(onPick: @escaping (URL?) -> Void) { self.onPick = onPick }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            onPick(urls.first)
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            onPick(nil)
        }
    }
}
