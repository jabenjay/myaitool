import SwiftUI
import UIKit
import PhotosUI
import CoreImage

struct QrToolView: View {
    @ObservedObject var prefs: AppPreferences
    var onOpenUrlInBrowser: ((String) -> Void)? = nil
    @State private var activeTab = 0 // 0: 生成, 1: 识码解码
    @State private var inputText = "Design by Jaben"
    @State private var centerText = ""
    @State private var centerLogo: UIImage?
    @State private var selectedLogoItem: PhotosPickerItem?
    @State private var pendingCropImage: UIImage?
    @State private var showCropSheet = false
    @State private var qrImage: UIImage?
    @State private var toastMsg: String?

    // 识码解码 & 批量扫码
    @State private var decodePhotoItem: PhotosPickerItem?
    @State private var decodedText = ""
    @State private var showSingleScanner = false
    @State private var showBatchScanner = false
    @State private var batchResultText = ""
    @State private var exportedShareURL: URL?
    @State private var shareQRImage: UIImage?
    @State private var showQRShareSheet = false

    private func regenerateQR() {
        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            qrImage = nil
            return
        }
        qrImage = JoolsQRGenerator.makeQRImage(
            from: inputText,
            size: 720,
            centerText: centerText,
            centerLogo: centerLogo
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            Picker("二维码模式", selection: $activeTab) {
                Text("生成二维码").tag(0)
                Text("识码解码").tag(1)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 6)

            if activeTab == 0 {
                generateTab
            } else {
                decodeTab
            }
        }
        .joolsPageBackground(prefs)
        .navigationTitle("二维码工具")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if qrImage == nil { regenerateQR() }
        }
        .onChange(of: selectedLogoItem) { item in
            Task {
                if let data = try? await item?.loadTransferable(type: Data.self),
                   let uiImg = UIImage(data: data) {
                    await MainActor.run {
                        pendingCropImage = uiImg
                        showCropSheet = true
                    }
                }
            }
        }
        .sheet(isPresented: $showQRShareSheet) {
            if let shareImg = shareQRImage {
                QrImageShareSheet(items: [shareImg])
            }
        }
        .sheet(isPresented: $showCropSheet) {
            if let cropImg = pendingCropImage {
                QrSquareCropSheet(
                    image: cropImg,
                    onCancel: {
                        showCropSheet = false
                        pendingCropImage = nil
                        selectedLogoItem = nil
                    },
                    onConfirm: { cropped in
                        centerLogo = cropped
                        centerText = ""
                        showCropSheet = false
                        pendingCropImage = nil
                        regenerateQR()
                    }
                )
            }
        }
        .onChange(of: decodePhotoItem) { item in
            Task {
                if let data = try? await item?.loadTransferable(type: Data.self),
                   let uiImg = UIImage(data: data),
                   let ciImg = CIImage(image: uiImg) {
                    let detector = CIDetector(ofType: CIDetectorTypeQRCode, context: nil, options: [CIDetectorAccuracy: CIDetectorAccuracyHigh])
                    let features = detector?.features(in: ciImg) as? [CIQRCodeFeature]
                    let msg = features?.compactMap(\.messageString).first ?? ""
                    await MainActor.run {
                        if !msg.isEmpty {
                            decodedText = msg
                        } else {
                            toastMsg = "未在图片中识别到二维码"
                        }
                    }
                }
            }
        }
        .fullScreenCover(isPresented: $showSingleScanner) {
            NavigationStack {
                QrScannerView { url in
                    showSingleScanner = false
                    if let onOpenUrlInBrowser {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                            onOpenUrlInBrowser(url)
                        }
                    } else {
                        decodedText = url
                    }
                }
                .toolbar {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button("关闭") { showSingleScanner = false }
                    }
                }
            }
        }
        .fullScreenCover(isPresented: $showBatchScanner) {
            BatchQrScannerView { codes in
                if !codes.isEmpty {
                    batchResultText = codes.joined(separator: "\n")
                }
            }
        }
        .sheet(isPresented: Binding(get: { exportedShareURL != nil }, set: { if !$0 { exportedShareURL = nil } })) {
            if let u = exportedShareURL {
                ShareLink(item: u) {
                    Label("分享 / 保存导出文件", systemImage: "square.and.arrow.up")
                }
                .presentationDetents([.medium])
            }
        }
        .alert(toastMsg ?? "", isPresented: Binding(get: { toastMsg != nil }, set: { if !$0 { toastMsg = nil } })) {
            Button("确定", role: .cancel) {}
        }
    }

    private var generateTab: some View {
        ScrollView {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("二维码内容").font(.system(size: 13, weight: .semibold))
                    TextEditor(text: $inputText)
                        .frame(minHeight: 90)
                        .padding(6)
                        .background(Color.primary.opacity(0.04))
                        .cornerRadius(12)
                }
                .padding(14)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)

                VStack(alignment: .leading, spacing: 8) {
                    Text("中央文字或图标（可选）").font(.system(size: 13, weight: .semibold))
                    HStack(spacing: 8) {
                        TextField("最多输入9个字", text: $centerText)
                            .textFieldStyle(.roundedBorder)
                            .lineLimit(1)
                            .onChange(of: centerText) { newVal in
                                if !newVal.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                    centerLogo = nil
                                }
                                regenerateQR()
                            }

                        PhotosPicker(selection: $selectedLogoItem, matching: .images) {
                            Label(centerLogo != nil ? "换图" : "选图片", systemImage: "photo")
                                .font(.system(size: 13, weight: .semibold))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(Color.accentColor.opacity(0.14))
                                .foregroundColor(.accentColor)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                        .buttonStyle(.plain)

                        if centerLogo != nil {
                            Button {
                                centerLogo = nil
                                selectedLogoItem = nil
                                regenerateQR()
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 18))
                                    .foregroundColor(.secondary)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(14)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)

                Button {
                    regenerateQR()
                } label: {
                    Text("生成二维码")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                }
                .buttonStyle(.borderedProminent)
                .disabled(inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                if let img = qrImage {
                    VStack(spacing: 12) {
                        Image(uiImage: img)
                            .interpolation(.none)
                            .resizable()
                            .frame(width: 220, height: 220)
                            .padding(14)
                            .background(Color.white)
                            .cornerRadius(18)

                        HStack(spacing: 8) {
                            Button {
                                UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                                toastMsg = "已保存到相册"
                            } label: {
                                Label("保存", systemImage: "square.and.arrow.down")
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                            }
                            .buttonStyle(.borderedProminent)

                            Button {
                                UIPasteboard.general.string = inputText
                                toastMsg = "已复制码内容"
                            } label: {
                                Label("复制", systemImage: "doc.on.doc")
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 8)
                            }
                            .buttonStyle(.bordered)

                            Button {
                                shareQRImage = img
                                showQRShareSheet = true
                            } label: {
                                Label("分享", systemImage: "square.and.arrow.up")
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 8)
                            }
                            .buttonStyle(.bordered)
                        }
                    }
                    .padding(16)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 20)
                }
            }
            .padding(16)
        }
    }

    private var decodeTab: some View {
        ScrollView {
            VStack(spacing: 14) {
                VStack(spacing: 10) {
                    HStack(spacing: 10) {
                        PhotosPicker(selection: $decodePhotoItem, matching: .images) {
                            Label("相册选图识别", systemImage: "photo.on.rectangle")
                                .font(.system(size: 13.5, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                        }
                        .buttonStyle(.borderedProminent)

                        Button {
                            showSingleScanner = true
                        } label: {
                            Label("相机扫一扫", systemImage: "qrcode.viewfinder")
                                .font(.system(size: 13.5, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                        }
                        .buttonStyle(.bordered)
                    }

                    Button {
                        showBatchScanner = true
                    } label: {
                        Label("批量扫码", systemImage: "viewfinder.circle")
                            .font(.system(size: 14, weight: .semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.bordered)
                }
                .padding(14)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)

                VStack(alignment: .leading, spacing: 10) {
                    Text("识别结果")
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundColor(.accentColor)
                    Text(decodedText.isEmpty ? "尚未识别内容，请选择二维码图片或扫码" : decodedText)
                        .font(.system(size: 13.5))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(Color.primary.opacity(0.04))
                        .cornerRadius(12)
                        .textSelection(.enabled)

                    if !decodedText.isEmpty {
                        Button("复制识别结果") {
                            UIPasteboard.general.string = decodedText
                            toastMsg = "已复制识别结果"
                        }
                        .buttonStyle(.bordered)
                    }
                }
                .padding(14)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)

                if !batchResultText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    let lines = batchResultText.components(separatedBy: .newlines).filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("批量扫码结果（共 \(lines.count) 条）")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundColor(.accentColor)
                            Spacer()
                            Menu {
                                Button("导出为 TXT") { exportBatch(lines: lines, format: "txt") }
                                Button("导出为 CSV") { exportBatch(lines: lines, format: "csv") }
                                Button("导出为 XLSX") { exportBatch(lines: lines, format: "xlsx") }
                            } label: {
                                Text("导出")
                                    .font(.system(size: 13.5, weight: .semibold))
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(Color.accentColor.opacity(0.14))
                                    .foregroundColor(.accentColor)
                                    .clipShape(Capsule())
                            }
                        }

                        TextEditor(text: $batchResultText)
                            .font(.system(size: 13))
                            .frame(minHeight: 150, maxHeight: 280)
                            .padding(6)
                            .background(Color.primary.opacity(0.04))
                            .cornerRadius(12)

                        HStack(spacing: 10) {
                            Button("全部复制") {
                                UIPasteboard.general.string = batchResultText
                                toastMsg = "已复制全部扫码内容"
                            }
                            .buttonStyle(.bordered)
                            .frame(maxWidth: .infinity)

                            Button("清空") {
                                batchResultText = ""
                            }
                            .buttonStyle(.bordered)
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .padding(14)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 18)
                }
            }
            .padding(16)
        }
    }

    private func xmlEsc(_ s: String) -> String {
        s.replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "'", with: "&apos;")
    }

    private func exportBatch(lines: [String], format: String) {
        guard !lines.isEmpty else { return }
        let fm = FileManager.default
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        let filesDir = docs.appendingPathComponent("files", isDirectory: true)
        try? fm.createDirectory(at: filesDir, withIntermediateDirectories: true)
        let outUrl = filesDir.appendingPathComponent("batch_scan_\(Int(Date().timeIntervalSince1970)).\(format)")

        if format == "txt" {
            let data = Data(lines.joined(separator: "\n").utf8)
            try? data.write(to: outUrl, options: .atomic)
            exportedShareURL = outUrl
        } else if format == "csv" {
            var body = "序号,扫码内容\n"
            for (idx, item) in lines.enumerated() {
                let esc = item.replacingOccurrences(of: "\"", with: "\"\"")
                body += "\(idx + 1),\"\(esc)\"\n"
            }
            var data = Data([0xEF, 0xBB, 0xBF])
            data.append(Data(body.utf8))
            try? data.write(to: outUrl, options: .atomic)
            exportedShareURL = outUrl
        } else if format == "xlsx" {
            let ct = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.worksheet+xml"/>
            </Types>
            """
            let rels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
            """
            let wb = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets><sheet name="批量扫码" sheetId="1" r:id="rId1"/></sheets>
            </workbook>
            """
            let wbrels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            </Relationships>
            """
            var sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
            sheet += "<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>序号</t></is></c><c r=\"B1\" t=\"inlineStr\"><is><t>扫码内容</t></is></c></row>"
            for (idx, line) in lines.enumerated() {
                let r = idx + 2
                sheet += "<row r=\"\(r)\"><c r=\"A\(r)\"><v>\(idx + 1)</v></c><c r=\"B\(r)\" t=\"inlineStr\"><is><t>\(xmlEsc(line))</t></is></c></row>"
            }
            sheet += "</sheetData></worksheet>"
            let entries: [(String, Data)] = [
                ("[Content_Types].xml", Data(ct.utf8)),
                ("_rels/.rels", Data(rels.utf8)),
                ("xl/workbook.xml", Data(wb.utf8)),
                ("xl/_rels/workbook.xml.rels", Data(wbrels.utf8)),
                ("xl/worksheets/sheet1.xml", Data(sheet.utf8))
            ]
            try? SimpleZipArchive.createZip(entries: entries, to: outUrl)
            exportedShareURL = outUrl
        }
    }
}


private struct QrSquareCropSheet: View {
    let image: UIImage
    let onCancel: () -> Void
    let onConfirm: (UIImage) -> Void

    @State private var scale: CGFloat = 1.0
    @State private var pinchBaseScale: CGFloat? = nil
    @State private var offset: CGSize = .zero
    @State private var dragStartOffset: CGSize? = nil
    @State private var cropBoxSize: CGFloat = 300
    @State private var fillWhite: Bool = true

    var body: some View {
        NavigationStack {
            VStack(spacing: 14) {
                GeometryReader { geo in
                    let boxSize = min(geo.size.width, geo.size.height)
                    let imgW = max(image.size.width, 1)
                    let imgH = max(image.size.height, 1)
                    let baseScale = max(boxSize / imgW, boxSize / imgH) * scale
                    let drawW = imgW * baseScale
                    let drawH = imgH * baseScale
                    let maxOx = abs(drawW - boxSize) / 2
                    let maxOy = abs(drawH - boxSize) / 2
                    let clampedX = min(max(offset.width, -maxOx), maxOx)
                    let clampedY = min(max(offset.height, -maxOy), maxOy)

                    ZStack {
                        (fillWhite ? Color.white : Color.black)
                        Image(uiImage: image)
                            .resizable()
                            .frame(width: drawW, height: drawH)
                            .offset(x: clampedX, y: clampedY)
                    }
                    .onAppear {
                        if boxSize > 10 { cropBoxSize = boxSize }
                    }
                    .onChange(of: boxSize) { newSz in
                        if newSz > 10 { cropBoxSize = newSz }
                    }
                    .frame(width: boxSize, height: boxSize)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12)
                            .stroke(Color.gray.opacity(0.55), lineWidth: 2)
                    )
                    .contentShape(Rectangle())
                    .gesture(
                        DragGesture()
                            .onChanged { value in
                                let base = dragStartOffset ?? offset
                                if dragStartOffset == nil { dragStartOffset = offset }
                                offset = CGSize(
                                    width: min(max(base.width + value.translation.width, -maxOx), maxOx),
                                    height: min(max(base.height + value.translation.height, -maxOy), maxOy)
                                )
                            }
                            .onEnded { _ in
                                dragStartOffset = nil
                            }
                    )
                    .simultaneousGesture(
                        MagnificationGesture()
                            .onChanged { val in
                                let base = pinchBaseScale ?? scale
                                if pinchBaseScale == nil { pinchBaseScale = scale }
                                scale = min(max(base * val, 0.25), 10.0)
                            }
                            .onEnded { _ in
                                pinchBaseScale = nil
                            }
                    )
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .aspectRatio(1, contentMode: .fit)
                .padding(.horizontal, 20)

                HStack {
                    Text("双指缩放（0.25x～10x），单指拖动位置")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                    Spacer()
                    Button {
                        fillWhite.toggle()
                    } label: {
                        Text(fillWhite ? "白底" : "黑底")
                            .font(.system(size: 12, weight: .semibold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(Color.accentColor.opacity(0.14))
                            .foregroundColor(.accentColor)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 20)

                Spacer()
            }
            .padding(.top, 16)
            .navigationTitle("裁切中心图标（1:1）")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("确认裁切") {
                        let outSize: CGFloat = 512
                        let imgW = max(image.size.width, 1)
                        let imgH = max(image.size.height, 1)
                        let refBox: CGFloat = max(cropBoxSize, 10)
                        let baseScale = max(refBox / imgW, refBox / imgH) * scale
                        let drawW = imgW * baseScale
                        let drawH = imgH * baseScale
                        let maxOx = abs(drawW - refBox) / 2
                        let maxOy = abs(drawH - refBox) / 2
                        let clampedX = min(max(offset.width, -maxOx), maxOx)
                        let clampedY = min(max(offset.height, -maxOy), maxOy)
                        let factor = outSize / refBox
                        let dstW = drawW * factor
                        let dstH = drawH * factor
                        let dstX = ((refBox - drawW) / 2 + clampedX) * factor
                        let dstY = ((refBox - drawH) / 2 + clampedY) * factor
                        let renderer = UIGraphicsImageRenderer(size: CGSize(width: outSize, height: outSize))
                        let cropped = renderer.image { _ in
                            (fillWhite ? UIColor.white : UIColor.black).setFill()
                            UIRectFill(CGRect(origin: .zero, size: CGSize(width: outSize, height: outSize)))
                            image.draw(in: CGRect(x: dstX, y: dstY, width: dstW, height: dstH))
                        }
                        onConfirm(cropped)
                    }
                    .fontWeight(.semibold)
                }
            }
        }
    }
}


private struct QrImageShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
