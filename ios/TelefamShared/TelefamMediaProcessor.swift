import Foundation

#if os(iOS)
import AVFoundation
import CryptoKit
import ImageIO
import Security
import UIKit

enum AppleMediaPickResult {
    case ready(UIImage)
    case rejected(String)
}

struct ApplePreparedMedia {
    let fileUrl: URL
    let fingerprintSha256: String
    let byteSize: Int
}

struct ApplePreparedPostPhoto: Identifiable, Equatable {
    let id = UUID().uuidString
    let fileUrl: URL
    let fingerprintSha256: String
    let dHash64: String
    let pHash64: String
    let byteSize: Int
    let previewImage: UIImage

    static func == (lhs: ApplePreparedPostPhoto, rhs: ApplePreparedPostPhoto) -> Bool {
        lhs.id == rhs.id && lhs.fingerprintSha256 == rhs.fingerprintSha256
    }
}

struct AppleInspectedVideo: Equatable {
    let fileUrl: URL
    let canonicalExt: String
    let mimeType: String
    let byteSize: Int64
    let durationMs: Int64
    let width: Int
    let height: Int
    let sha256: String
    let suggestedThumbnails: [UIImage]
}

enum TelefamMediaProcessor {
    static let maxUploadBytes: Int = 10 * 1024 * 1024 // 10 MB strict image cap
    static let maxVideoUploadBytes: Int64 = 200 * 1024 * 1024 // 200 MB strict video cap
    static let maxSubtitleBytes: Int64 = 2 * 1024 * 1024 // 2 MB strict subtitle cap

    static func validateAndDecodePick(data: Data, declaredExtension: String) -> AppleMediaPickResult {
        guard !data.isEmpty, data.count <= maxUploadBytes else {
            return .rejected(data.count > maxUploadBytes ? "FILE_TOO_LARGE" : "EMPTY_FILE")
        }

        let inspection = TelefamCoreBridge.inspectMediaData(
            data,
            declaredExt: declaredExtension,
            maxBytes: Int64(maxUploadBytes)
        )
        guard inspection.valid else {
            return .rejected(inspection.errorCode)
        }

        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetCount(source) > 0,
              let uiImage = UIImage(data: data) else {
            return .rejected("DECODE_FAILED")
        }

        let normalized = normalizeOrientation(uiImage)
        return .ready(normalized)
    }

    static func cropStripExifAndSave(
        source: UIImage,
        normalizedCropRect: CGRect,
        isAvatar: Bool,
        outputDir: URL
    ) -> ApplePreparedMedia? {
        let normalized = normalizeOrientation(source)
        guard let cgSource = normalized.cgImage else { return nil }

        let imgW = CGFloat(cgSource.width)
        let imgH = CGFloat(cgSource.height)
        guard imgW >= 16, imgH >= 16 else { return nil }

        let clampedX = max(0.0, min(normalizedCropRect.origin.x, 0.95))
        let clampedY = max(0.0, min(normalizedCropRect.origin.y, 0.95))
        let clampedW = max(0.05, min(normalizedCropRect.size.width, 1.0 - clampedX))
        let clampedH = max(0.05, min(normalizedCropRect.size.height, 1.0 - clampedY))

        let pixelCrop = CGRect(
            x: floor(clampedX * imgW),
            y: floor(clampedY * imgH),
            width: max(16, floor(clampedW * imgW)),
            height: max(16, floor(clampedH * imgH))
        )

        guard let croppedCg = cgSource.cropping(to: pixelCrop) else { return nil }
        let croppedUi = UIImage(cgImage: croppedCg)

        let targetW: CGFloat = isAvatar ? 720 : 1440
        let targetH: CGFloat = isAvatar ? 720 : 810
        let aspectW = CGFloat(croppedCg.width)
        let aspectH = CGFloat(croppedCg.height)
        let scale = min(1.0, min(targetW / aspectW, targetH / aspectH))
        let outSize = CGSize(
            width: max(16, floor(aspectW * scale)),
            height: max(16, floor(aspectH * scale))
        )

        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: outSize, format: format)
        let cleanImage = renderer.image { _ in
            UIColor.black.setFill()
            UIRectFill(CGRect(origin: .zero, size: outSize))
            croppedUi.draw(in: CGRect(origin: .zero, size: outSize))
        }

        var jpegData: Data?
        for quality in [0.88, 0.78, 0.68, 0.56] {
            if let encoded = cleanImage.jpegData(compressionQuality: CGFloat(quality)),
               encoded.count <= maxUploadBytes {
                jpegData = encoded
                break
            }
        }
        guard let finalBytes = jpegData else { return nil }

        let fingerprint = TelefamCoreBridge.sha256HexData(finalBytes)
        guard let targetUrl = writeCleanProtectedFile(data: finalBytes, ext: "jpg", outputDir: outputDir) else {
            return nil
        }
        return ApplePreparedMedia(
            fileUrl: targetUrl,
            fingerprintSha256: fingerprint,
            byteSize: finalBytes.count
        )
    }

    static func preparePostPhoto(
        data: Data,
        declaredExtension: String,
        outputDir: URL
    ) -> ApplePreparedPostPhoto? {
        guard !data.isEmpty, data.count <= maxUploadBytes else { return nil }
        let ext = declaredExtension.isEmpty ? "jpg" : declaredExtension.lowercased()
        let inspect = TelefamCoreBridge.inspectAnyMediaData(data, declaredExt: ext, maxBytes: Int64(maxUploadBytes))
        guard (inspect["valid"] as? Bool) == true,
              (inspect["category"] as? String) == "image" else {
            return nil
        }

        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetCount(source) > 0,
              let rawUi = UIImage(data: data) else {
            return nil
        }

        let normalized = normalizeOrientation(rawUi)
        let targetMax: CGFloat = 1920
        let scale = min(1.0, targetMax / max(normalized.size.width, max(normalized.size.height, 1)))
        let outSize = CGSize(
            width: max(16, floor(normalized.size.width * scale)),
            height: max(16, floor(normalized.size.height * scale))
        )

        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: outSize, format: format)
        let cleanImage = renderer.image { _ in
            UIColor.black.setFill()
            UIRectFill(CGRect(origin: .zero, size: outSize))
            normalized.draw(in: CGRect(origin: .zero, size: outSize))
        }

        var jpegData: Data?
        for quality in [0.90, 0.80, 0.70, 0.58] {
            if let encoded = cleanImage.jpegData(compressionQuality: CGFloat(quality)),
               encoded.count <= maxUploadBytes {
                jpegData = encoded
                break
            }
        }
        guard let finalBytes = jpegData else { return nil }

        let fingerprint = TelefamCoreBridge.sha256HexData(finalBytes)
        let (dHash64, pHash64) = computePerceptualHashes(for: cleanImage)
        guard let targetUrl = writeCleanProtectedFile(data: finalBytes, ext: "jpg", outputDir: outputDir) else {
            return nil
        }
        return ApplePreparedPostPhoto(
            fileUrl: targetUrl,
            fingerprintSha256: fingerprint,
            dHash64: dHash64,
            pHash64: pHash64,
            byteSize: finalBytes.count,
            previewImage: cleanImage
        )
    }

    static func inspectPostVideo(fileUrl: URL) async -> AppleInspectedVideo? {
        guard let attrs = try? FileManager.default.attributesOfItem(atPath: fileUrl.path),
              let sizeNum = attrs[.size] as? NSNumber else {
            return nil
        }
        let byteSize = sizeNum.int64Value
        guard byteSize > 16, byteSize <= maxVideoUploadBytes else {
            return nil
        }

        guard let handle = try? FileHandle(forReadingFrom: fileUrl) else { return nil }
        defer { try? handle.close() }
        let headData = (try? handle.read(upToCount: 64)) ?? Data()
        guard headData.count >= 12 else { return nil }

        let ext = fileUrl.pathExtension.isEmpty ? "mp4" : fileUrl.pathExtension.lowercased()
        let inspection = TelefamCoreBridge.inspectAnyMediaData(headData, declaredExt: ext, maxBytes: maxVideoUploadBytes)
        guard (inspection["valid"] as? Bool) == true,
              (inspection["category"] as? String) == "video" else {
            return nil
        }
        let canonicalExt = (inspection["canonicalExt"] as? String) ?? "mp4"
        let mimeType = (inspection["detectedMime"] as? String) ?? "video/mp4"

        let sha256 = streamingSha256Hex(fileUrl: fileUrl) ?? ""

        let asset = AVURLAsset(url: fileUrl)
        let durationTime = try? await asset.load(.duration)
        let durationSeconds = durationTime.map { CMTimeGetSeconds($0) } ?? 0
        let durationMs = max(1000, Int64((durationSeconds.isFinite ? durationSeconds : 1.0) * 1000.0))

        var width = 1280
        var height = 720
        if let tracks = try? await asset.loadTracks(withMediaType: .video),
           let track = tracks.first {
            let natural = (try? await track.load(.naturalSize)) ?? CGSize(width: 1280, height: 720)
            let transform = (try? await track.load(.preferredTransform)) ?? .identity
            let transformed = natural.applying(transform)
            width = max(16, Int(abs(transformed.width)))
            height = max(16, Int(abs(transformed.height)))
        }

        let thumbs = await extractVideoThumbnails(fileUrl: fileUrl, startMs: 0, endMs: durationMs, count: 5)
        return AppleInspectedVideo(
            fileUrl: fileUrl,
            canonicalExt: canonicalExt,
            mimeType: mimeType,
            byteSize: byteSize,
            durationMs: durationMs,
            width: width,
            height: height,
            sha256: sha256,
            suggestedThumbnails: thumbs
        )
    }

    static func extractVideoThumbnails(
        fileUrl: URL,
        startMs: Int64,
        endMs: Int64,
        count: Int = 5
    ) async -> [UIImage] {
        let asset = AVURLAsset(url: fileUrl)
        let generator = AVAssetImageGenerator(asset: asset)
        generator.appliesPreferredTrackTransform = true
        generator.maximumSize = CGSize(width: 480, height: 480)
        generator.requestedTimeToleranceBefore = CMTime(milliseconds: 250)
        generator.requestedTimeToleranceAfter = CMTime(milliseconds: 250)

        let span = max(500, endMs - startMs)
        let steps = max(1, count)
        var results: [UIImage] = []
        results.reserveCapacity(steps)
        for i in 0..<steps {
            let fraction = steps == 1 ? 0.5 : Double(i) / Double(steps - 1)
            let tMs = startMs + Int64(Double(span) * fraction)
            let cmTime = CMTime(value: tMs, timescale: 1000)
            if let cgImg = try? generator.copyCGImage(at: cmTime, actualTime: nil) {
                results.append(UIImage(cgImage: cgImg))
            }
        }
        return results
    }

    static func prepareSubtitleFile(from sourceUrl: URL, outputDir: URL) -> (fileUrl: URL, ext: String)? {
        let didAccess = sourceUrl.startAccessingSecurityScopedResource()
        defer {
            if didAccess { sourceUrl.stopAccessingSecurityScopedResource() }
        }
        guard let data = try? Data(contentsOf: sourceUrl),
              !data.isEmpty,
              Int64(data.count) <= maxSubtitleBytes else {
            return nil
        }
        let ext = sourceUrl.pathExtension.isEmpty ? "vtt" : sourceUrl.pathExtension.lowercased()
        let inspect = TelefamCoreBridge.inspectAnyMediaData(data, declaredExt: ext, maxBytes: maxSubtitleBytes)
        guard (inspect["valid"] as? Bool) == true,
              (inspect["category"] as? String) == "subtitle" else {
            return nil
        }
        let canonicalExt = (inspect["canonicalExt"] as? String) ?? "vtt"
        guard let cleanUrl = writeCleanProtectedFile(data: data, ext: canonicalExt, outputDir: outputDir) else {
            return nil
        }
        return (cleanUrl, canonicalExt)
    }

    static func computePerceptualHashes(for image: UIImage) -> (dHash64: String, pHash64: String) {
        let gray9x8 = downsampleLumaBytes(image: image, width: 9, height: 8)
        let gray32x32 = downsampleLumaBytes(image: image, width: 32, height: 32)
        return (
            TelefamCoreBridge.computeDHash64(gray9x8),
            TelefamCoreBridge.computePHash64(gray32x32)
        )
    }

    private static func downsampleLumaBytes(image: UIImage, width: Int, height: Int) -> Data {
        guard let cg = image.cgImage else { return Data(count: width * height) }
        var luma = Data(count: width * height)
        luma.withUnsafeMutableBytes { rawBuf in
            guard let ptr = rawBuf.baseAddress else { return }
            let colorSpace = CGColorSpaceCreateDeviceGray()
            if let ctx = CGContext(
                data: ptr,
                width: width,
                height: height,
                bitsPerComponent: 8,
                bytesPerRow: width,
                space: colorSpace,
                bitmapInfo: CGImageAlphaInfo.none.rawValue
            ) {
                ctx.interpolationQuality = .medium
                ctx.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))
            }
        }
        return luma
    }

    private static func streamingSha256Hex(fileUrl: URL) -> String? {
        guard let handle = try? FileHandle(forReadingFrom: fileUrl) else { return nil }
        defer { try? handle.close() }
        var hasher = SHA256()
        while autoreleasepool(invoking: {
            let chunk = (try? handle.read(upToCount: 262_144)) ?? Data()
            if chunk.isEmpty { return false }
            hasher.update(data: chunk)
            return true
        }) {}
        return hasher.finalize().map { String(format: "%02x", $0) }.joined()
    }

    private static func writeCleanProtectedFile(data: Data, ext: String, outputDir: URL) -> URL? {
        var randomBytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, randomBytes.count, &randomBytes)
        let randomHex = randomBytes.map { String(format: "%02x", $0) }.joined()
        var targetUrl = outputDir.appendingPathComponent("tf_media_\(randomHex).\(ext)")
        do {
            try FileManager.default.createDirectory(at: outputDir, withIntermediateDirectories: true)
            try data.write(to: targetUrl, options: [.atomic, .completeFileProtectionUnlessOpen])
            var res = URLResourceValues()
            res.isExcludedFromBackup = true
            try? targetUrl.setResourceValues(res)
            return targetUrl
        } catch {
            return nil
        }
    }

    private static func normalizeOrientation(_ image: UIImage) -> UIImage {
        if image.imageOrientation == .up { return image }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: image.size, format: format)
        return renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: image.size))
        }
    }
}
#endif
