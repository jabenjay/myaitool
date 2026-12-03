import SwiftUI
import AudioToolbox
import AVFoundation
import PhotosUI
import CoreImage
import UIKit

struct QrCameraPreview: UIViewRepresentable {
    let isActive: Bool
    var continuousMode: Bool = false
    let onDetected: (String) -> Void
    var onPresenceLost: (() -> Void)? = nil
    let onPermissionDenied: () -> Void

    final class PreviewUIView: UIView {
        var previewLayer: AVCaptureVideoPreviewLayer?

        override func layoutSubviews() {
            super.layoutSubviews()
            previewLayer?.frame = bounds
        }
    }

    final class Coordinator: NSObject, AVCaptureMetadataOutputObjectsDelegate {
        var isActive: Bool
        var continuousMode: Bool
        let onDetected: (String) -> Void
        var onPresenceLost: (() -> Void)?
        let onPermissionDenied: () -> Void
        var session: AVCaptureSession?
        private var isConfigured = false
        private var unlockWorkItem: DispatchWorkItem?

        init(
            isActive: Bool,
            continuousMode: Bool,
            onDetected: @escaping (String) -> Void,
            onPresenceLost: (() -> Void)?,
            onPermissionDenied: @escaping () -> Void
        ) {
            self.isActive = isActive
            self.continuousMode = continuousMode
            self.onDetected = onDetected
            self.onPresenceLost = onPresenceLost
            self.onPermissionDenied = onPermissionDenied
        }

        func startIfAuthorized(in view: PreviewUIView) {
            let status = AVCaptureDevice.authorizationStatus(for: .video)
            switch status {
            case .authorized:
                configureAndStart(in: view)
            case .notDetermined:
                AVCaptureDevice.requestAccess(for: .video) { [weak self, weak view] granted in
                    DispatchQueue.main.async {
                        guard let self, let view else { return }
                        if granted {
                            self.configureAndStart(in: view)
                        } else {
                            self.onPermissionDenied()
                        }
                    }
                }
            case .denied, .restricted:
                DispatchQueue.main.async {
                    self.onPermissionDenied()
                }
            @unknown default:
                break
            }
        }

        private func configureAndStart(in view: PreviewUIView) {
            if isConfigured {
                if let session, !session.isRunning {
                    DispatchQueue.global(qos: .userInitiated).async {
                        session.startRunning()
                    }
                }
                return
            }

            let session = AVCaptureSession()
            session.beginConfiguration()

            guard let device = AVCaptureDevice.default(for: .video),
                  let input = try? AVCaptureDeviceInput(device: device),
                  session.canAddInput(input) else {
                session.commitConfiguration()
                return
            }
            session.addInput(input)

            let output = AVCaptureMetadataOutput()
            if session.canAddOutput(output) {
                session.addOutput(output)
                output.setMetadataObjectsDelegate(self, queue: .main)
                let wanted: [AVMetadataObject.ObjectType] = [.qr, .ean13, .ean8, .code128, .dataMatrix, .pdf417]
                output.metadataObjectTypes = wanted.filter { output.availableMetadataObjectTypes.contains($0) }
            }
            session.commitConfiguration()

            let preview = AVCaptureVideoPreviewLayer(session: session)
            preview.videoGravity = .resizeAspectFill
            preview.frame = view.bounds
            view.previewLayer?.removeFromSuperlayer()
            view.previewLayer = preview
            view.layer.insertSublayer(preview, at: 0)

            self.session = session
            self.isConfigured = true

            DispatchQueue.global(qos: .userInitiated).async {
                session.startRunning()
            }
        }

        func metadataOutput(
            _ output: AVCaptureMetadataOutput,
            didOutput metadataObjects: [AVMetadataObject],
            from connection: AVCaptureConnection
        ) {
            guard isActive else { return }
            if let obj = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
               let val = obj.stringValue, !val.isEmpty {
                if continuousMode {
                    unlockWorkItem?.cancel()
                    let item = DispatchWorkItem { [weak self] in
                        self?.onPresenceLost?()
                    }
                    unlockWorkItem = item
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.55, execute: item)
                } else {
                    isActive = false
                }
                DispatchQueue.main.async {
                    self.onDetected(val)
                }
            }
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(
            isActive: isActive,
            continuousMode: continuousMode,
            onDetected: onDetected,
            onPresenceLost: onPresenceLost,
            onPermissionDenied: onPermissionDenied
        )
    }

    func makeUIView(context: Context) -> PreviewUIView {
        let view = PreviewUIView()
        view.backgroundColor = .black
        context.coordinator.startIfAuthorized(in: view)
        return view
    }

    func updateUIView(_ uiView: PreviewUIView, context: Context) {
        context.coordinator.isActive = isActive
        context.coordinator.continuousMode = continuousMode
        context.coordinator.onPresenceLost = onPresenceLost
        uiView.previewLayer?.frame = uiView.bounds
        if isActive, let session = context.coordinator.session, !session.isRunning {
            DispatchQueue.global(qos: .userInitiated).async {
                session.startRunning()
            }
        }
    }

    static func dismantleUIView(_ uiView: PreviewUIView, coordinator: Coordinator) {
        let session = coordinator.session
        DispatchQueue.global(qos: .userInitiated).async {
            session?.stopRunning()
        }
    }
}

struct QrScannerView: View {
    let onOpenUrlInBrowser: (String) -> Void
    @State private var scannedValue: String?
    @State private var selectedPhoto: PhotosPickerItem?
    @State private var permissionDenied = false
    @State private var isScanningActive = true

    var body: some View {
        ZStack(alignment: .bottom) {
            QrCameraPreview(
                isActive: isScanningActive,
                onDetected: { code in
                    handleScannedCode(code)
                },
                onPermissionDenied: {
                    permissionDenied = true
                }
            )
            .ignoresSafeArea()

            if permissionDenied {
                VStack(spacing: 12) {
                    Image(systemName: "camera.fill")
                        .font(.system(size: 32))
                        .foregroundColor(.white)
                    Text("未获得相机权限，请在系统设置中开启相机访问权限")
                        .font(.system(size: 13.5))
                        .foregroundColor(.white)
                        .multilineTextAlignment(.center)
                    Button("前往系统设置") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                    .buttonStyle(.borderedProminent)
                }
                .padding(20)
                .background(.ultraThinMaterial)
                .cornerRadius(18)
                .padding(24)
                .frame(maxHeight: .infinity, alignment: .center)
            }

            VStack(spacing: 12) {
                if let val = scannedValue {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("识别结果（长按可选中）")
                            .font(.system(size: 13, weight: .bold))
                        ScrollView(.vertical, showsIndicators: true) {
                            Text(val)
                                .font(.system(size: 14))
                                .textSelection(.enabled)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .frame(minHeight: 54, maxHeight: 160)
                        .padding(10)
                        .background(Color(uiColor: .secondarySystemGroupedBackground).opacity(0.85))
                        .cornerRadius(10)

                        HStack(spacing: 10) {
                            Button("复制") {
                                UIPasteboard.general.string = val
                            }
                            .buttonStyle(.borderedProminent)
                            .frame(maxWidth: .infinity)

                            Button("继续扫") {
                                scannedValue = nil
                                isScanningActive = true
                            }
                            .buttonStyle(.bordered)
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(.ultraThinMaterial)
                    .cornerRadius(16)
                }

                PhotosPicker(selection: $selectedPhoto, matching: .images) {
                    Label("从相册识别二维码", systemImage: "photo.on.rectangle")
                        .font(.system(size: 14, weight: .semibold))
                        .padding(.horizontal, 18)
                        .padding(.vertical, 10)
                        .background(.ultraThinMaterial)
                        .clipShape(Capsule())
                }
            }
            .padding(16)
        }
        .navigationTitle("扫一扫")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if scannedValue == nil {
                isScanningActive = true
            }
        }
        .onChange(of: selectedPhoto) { item in
            Task {
                if let data = try? await item?.loadTransferable(type: Data.self),
                   let uiImg = UIImage(data: data),
                   let ciImg = CIImage(image: uiImg) {
                    let detector = CIDetector(
                        ofType: CIDetectorTypeQRCode,
                        context: nil,
                        options: [CIDetectorAccuracy: CIDetectorAccuracyHigh]
                    )
                    let features = detector?.features(in: ciImg) as? [CIQRCodeFeature]
                    if let msg = features?.first?.messageString {
                        handleScannedCode(msg)
                    }
                }
            }
        }
    }

    private func isHttpUrl(_ str: String) -> Bool {
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        let lower = trimmed.lowercased()
        if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
            return URL(string: trimmed)?.host?.isEmpty == false
        }
        return matchesWwwDomain(trimmed)
    }

    private func matchesWwwDomain(_ str: String) -> Bool {
        let pattern = "^www\\.[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*\\.[a-zA-Z]{2,}(/.*|\\?.*)?$"
        return str.range(of: pattern, options: .regularExpression) != nil
    }

    private func isCustomAppScheme(_ str: String) -> Bool {
        guard let range = str.range(of: "://") else { return false }
        let scheme = String(str[..<range.lowerBound])
        let rest = String(str[range.upperBound...])
        guard !rest.isEmpty else { return false }
        let pattern = "^[a-zA-Z][a-zA-Z0-9+.-]{1,30}$"
        return scheme.range(of: pattern, options: .regularExpression) != nil
    }

    private func handleScannedCode(_ raw: String) {
        let code = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !code.isEmpty else { return }
        isScanningActive = false
        UINotificationFeedbackGenerator().notificationOccurred(.success)

        if isHttpUrl(code) {
            let normalized = matchesWwwDomain(code) ? "https://\(code)" : code
            openWebOrAppLink(normalized)
        } else if isCustomAppScheme(code), let appUrl = URL(string: code) {
            UIApplication.shared.open(appUrl, options: [:]) { success in
                if !success {
                    DispatchQueue.main.async {
                        self.onOpenUrlInBrowser(code)
                    }
                }
            }
        } else {
            // 非链接文本/数字：不跳转浏览器或外部App，仅展示可选文本框与复制按钮
            scannedValue = code
        }
    }

    private func openWebOrAppLink(_ urlStr: String) {
        guard let url = URL(string: urlStr) else {
            onOpenUrlInBrowser(urlStr)
            return
        }
        let host = url.host?.lowercased() ?? ""
        if host == "qr.alipay.com",
           let encoded = urlStr.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
           let alipayUrl = URL(string: "alipays://platformapi/startapp?saId=10000007&qrcode=\(encoded)") {
            UIApplication.shared.open(alipayUrl, options: [:]) { ok in
                if !ok {
                    DispatchQueue.main.async { self.onOpenUrlInBrowser(urlStr) }
                }
            }
            return
        }
        if (host == "t.me" || host == "telegram.me" || host == "telegram.dog") {
            let path = url.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            if !path.isEmpty && !path.contains("/"),
               let encoded = path.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
               let tgUrl = URL(string: "tg://resolve?domain=\(encoded)") {
                UIApplication.shared.open(tgUrl, options: [:]) { ok in
                    if !ok {
                        DispatchQueue.main.async { self.onOpenUrlInBrowser(urlStr) }
                    }
                }
                return
            }
        }
        // 先尝试 Universal Link 直达对应已安装 App（如微信/微信公众号、小红书、抖音、淘宝、B站等），未安装则自动回退内置轻量浏览器
        UIApplication.shared.open(url, options: [.universalLinksOnly: true]) { ok in
            if !ok {
                DispatchQueue.main.async {
                    self.onOpenUrlInBrowser(urlStr)
                }
            }
        }
    }
}


struct BatchQrScannerView: View {
    let onFinish: ([String]) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var allowDuplicates = false
    @State private var recordedCodes: [String] = []
    @State private var statusTip = "连续扫码中，每扫一个码自动记录"
    @State private var isRedFlashing = false
    @State private var permissionDenied = false
    @State private var lastCandidate = ""
    @State private var lastCandidateDate = Date.distantPast
    @State private var activeLockedCode: String? = nil

    var body: some View {
        ZStack {
            QrCameraPreview(
                isActive: true,
                continuousMode: true,
                onDetected: { code in
                    handleDetected(code)
                },
                onPresenceLost: {
                    activeLockedCode = nil
                    lastCandidate = ""
                },
                onPermissionDenied: {
                    permissionDenied = true
                }
            )
            .ignoresSafeArea()

            // Viewfinder frame
            RoundedRectangle(cornerRadius: 18)
                .stroke(isRedFlashing ? Color.red : Color.accentColor, lineWidth: 3.5)
                .frame(width: 240, height: 240)
                .animation(.easeInOut(duration: 0.15), value: isRedFlashing)

            VStack {
                HStack {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 36, height: 36)
                            .background(Color.black.opacity(0.5))
                            .clipShape(Circle())
                    }
                    Spacer()
                    Text("批量扫码 (\(recordedCodes.count))")
                        .font(.system(size: 16.5, weight: .semibold))
                        .foregroundColor(.white)
                    Spacer()
                    Button {
                        onFinish(recordedCodes)
                        dismiss()
                    } label: {
                        Text("结束")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(Color.accentColor)
                            .clipShape(Capsule())
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)

                Spacer()

                VStack(spacing: 12) {
                    Toggle(isOn: $allowDuplicates) {
                        Text("记录重复值")
                            .font(.system(size: 13.5, weight: .medium))
                            .foregroundColor(.white)
                    }
                    .toggleStyle(SwitchToggleStyle(tint: .accentColor))
                    .fixedSize()
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.62))
                    .clipShape(Capsule())

                    Text(statusTip)
                        .font(.system(size: 13))
                        .foregroundColor(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                        .background(isRedFlashing ? Color.red.opacity(0.82) : Color.black.opacity(0.58))
                        .clipShape(Capsule())
                }
                .padding(.bottom, 36)
            }
        }
        .alert("未获得相机权限", isPresented: $permissionDenied) {
            Button("去设置") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
            Button("关闭", role: .cancel) { dismiss() }
        } message: {
            Text("请在系统设置中开启相机权限以使用批量扫码")
        }
    }

    private func handleDetected(_ code: String) {
        guard activeLockedCode == nil else { return }
        let now = Date()
        if code == lastCandidate && now.timeIntervalSince(lastCandidateDate) <= 1.2 {
            activeLockedCode = code
            if recordedCodes.contains(code) && !allowDuplicates {
                isRedFlashing = true
                statusTip = "重复内容已跳过：\(String(code.prefix(18)))"
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                    isRedFlashing = false
                }
            } else {
                recordedCodes.append(code)
                AudioServicesPlaySystemSound(1057)
                statusTip = "已记录第 \(recordedCodes.count) 条：\(String(code.prefix(18)))"
            }
        } else {
            lastCandidate = code
            lastCandidateDate = now
        }
    }
}
