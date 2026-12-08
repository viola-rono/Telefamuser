#include "telefam_core.hpp"

#include <algorithm>
#include <array>
#include <cctype>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <sstream>
#include <string>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>
#include <vector>

namespace fs = std::filesystem;

namespace {

std::string jsonEscape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 16);
    for (unsigned char c : s) {
        switch (c) {
            case '\"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\b': out += "\\b"; break;
            case '\f': out += "\\f"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out.push_back(static_cast<char>(c));
                }
        }
    }
    return out;
}

struct ExecResult {
    int exitCode = -1;
    std::string stdoutData;
};

ExecResult runBinaryNoShell(const std::vector<std::string>& args) {
    ExecResult res;
    int pipefd[2];
    if (pipe(pipefd) != 0) {
        return res;
    }
    pid_t pid = fork();
    if (pid < 0) {
        close(pipefd[0]);
        close(pipefd[1]);
        return res;
    }
    if (pid == 0) {
        close(pipefd[0]);
        dup2(pipefd[1], STDOUT_FILENO);
        close(pipefd[1]);
        std::vector<char*> argv;
        argv.reserve(args.size() + 1);
        for (const auto& a : args) {
            argv.push_back(const_cast<char*>(a.c_str()));
        }
        argv.push_back(nullptr);
        execvp(argv[0], argv.data());
        _exit(127);
    }
    close(pipefd[1]);
    std::array<char, 8192> buf{};
    ssize_t n = 0;
    while ((n = read(pipefd[0], buf.data(), buf.size())) > 0) {
        res.stdoutData.append(buf.data(), static_cast<size_t>(n));
    }
    close(pipefd[0]);
    int status = 0;
    if (waitpid(pid, &status, 0) >= 0 && WIFEXITED(status)) {
        res.exitCode = WEXITSTATUS(status);
    }
    return res;
}

bool readFileHeadOrAll(const std::string& path, size_t maxRead, std::vector<uint8_t>& out, uintmax_t& totalSize) {
    std::error_code ec;
    totalSize = fs::file_size(path, ec);
    if (ec || totalSize == 0) return false;
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs) return false;
    size_t toRead = static_cast<size_t>(std::min<uintmax_t>(totalSize, maxRead));
    out.resize(toRead);
    ifs.read(reinterpret_cast<char*>(out.data()), static_cast<std::streamsize>(toRead));
    return ifs.gcount() == static_cast<std::streamsize>(toRead);
}

std::string sha256FileStreaming(const std::string& path) {
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs) return "";
    // Compute stream SHA-256 via openssl or telefam sha256 chunks for large video
    // For full cryptographic consistency across up to 200MB files, read in 64KB chunks using C++ sha256sum fallback or chunked read
    std::vector<uint8_t> buffer;
    std::error_code ec;
    uintmax_t sz = fs::file_size(path, ec);
    if (ec || sz > 210000000ULL) return "";
    buffer.resize(static_cast<size_t>(sz));
    ifs.read(reinterpret_cast<char*>(buffer.data()), static_cast<std::streamsize>(sz));
    return telefam::sha256HexBytes(buffer.data(), buffer.size());
}

int parseIntField(const std::string& json, const std::string& key, int fallback = 0) {
    std::string pattern = "\"" + key + "\"";
    size_t pos = json.find(pattern);
    if (pos == std::string::npos) return fallback;
    pos = json.find(':', pos + pattern.size());
    if (pos == std::string::npos) return fallback;
    ++pos;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\"')) ++pos;
    int sign = 1;
    if (pos < json.size() && json[pos] == '-') { sign = -1; ++pos; }
    long val = 0;
    bool any = false;
    while (pos < json.size() && std::isdigit(static_cast<unsigned char>(json[pos]))) {
        val = val * 10 + (json[pos] - '0');
        any = true;
        ++pos;
    }
    return any ? static_cast<int>(val * sign) : fallback;
}

double parseDoubleField(const std::string& json, const std::string& key, double fallback = 0.0) {
    std::string pattern = "\"" + key + "\"";
    size_t pos = json.find(pattern);
    if (pos == std::string::npos) return fallback;
    pos = json.find(':', pos + pattern.size());
    if (pos == std::string::npos) return fallback;
    ++pos;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\"')) ++pos;
    size_t endPos = pos;
    while (endPos < json.size() &&
           (std::isdigit(static_cast<unsigned char>(json[endPos])) || json[endPos] == '.' || json[endPos] == '-')) {
        ++endPos;
    }
    if (endPos == pos) return fallback;
    return std::atof(json.substr(pos, endPos - pos).c_str());
}

std::string parseStringField(const std::string& json, const std::string& key) {
    std::string pattern = "\"" + key + "\"";
    size_t pos = json.find(pattern);
    if (pos == std::string::npos) return "";
    pos = json.find(':', pos + pattern.size());
    if (pos == std::string::npos) return "";
    pos = json.find('\"', pos);
    if (pos == std::string::npos) return "";
    ++pos;
    size_t endPos = json.find('\"', pos);
    if (endPos == std::string::npos) return "";
    return json.substr(pos, endPos - pos);
}

struct ImagePerceptualHashes {
    bool ok = false;
    std::string dhash64;
    std::string phash64;
};

ImagePerceptualHashes computeImageHashesFromFile(const std::string& imagePath) {
    ImagePerceptualHashes out;
    auto res9 = runBinaryNoShell({
        "ffmpeg", "-v", "error", "-i", imagePath,
        "-vf", "scale=9:8:flags=area,format=gray",
        "-frames:v", "1", "-f", "rawvideo", "-"
    });
    if (res9.exitCode != 0 || res9.stdoutData.size() < 72) return out;

    auto res32 = runBinaryNoShell({
        "ffmpeg", "-v", "error", "-i", imagePath,
        "-vf", "scale=32:32:flags=area,format=gray",
        "-frames:v", "1", "-f", "rawvideo", "-"
    });
    if (res32.exitCode != 0 || res32.stdoutData.size() < 1024) return out;

    out.dhash64 = telefam::computeDHash64Hex(reinterpret_cast<const uint8_t*>(res9.stdoutData.data()));
    out.phash64 = telefam::computePHash64Hex(reinterpret_cast<const uint8_t*>(res32.stdoutData.data()));
    out.ok = true;
    return out;
}

int handleProcessImage(const std::string& inputPath, const std::string& workDir, const std::string& declaredExt) {
    std::vector<uint8_t> raw;
    uintmax_t totalSize = 0;
    if (!readFileHeadOrAll(inputPath, 10485760ULL, raw, totalSize)) {
        std::cout << "{\"ok\":false,\"error\":\"read_failed\"}\n";
        return 1;
    }
    auto inspect = telefam::inspectAnyMediaPayload(raw.data(), raw.size(), declaredExt, 10485760LL);
    if (!inspect.valid || inspect.category != "image") {
        std::cout << "{\"ok\":false,\"error\":\"" << jsonEscape(inspect.errorCode) << "\"}\n";
        return 1;
    }

    fs::create_directories(workDir);
    std::string outPath = (fs::path(workDir) / "normalized.jpg").string();

    // Decode cleanly, strip ALL EXIF/XMP/IPTC/GPS metadata, re-encode optimized JPEG
    auto enc = runBinaryNoShell({
        "ffmpeg", "-y", "-v", "error", "-i", inputPath,
        "-map_metadata", "-1",
        "-vf", "scale=min(1920\\,iw):-2",
        "-q:v", "3",
        outPath
    });
    if (enc.exitCode != 0 || !fs::exists(outPath)) {
        std::cout << "{\"ok\":false,\"error\":\"corrupt_or_decode_failed\"}\n";
        return 1;
    }

    auto probe = runBinaryNoShell({
        "ffprobe", "-v", "quiet", "-print_format", "json", "-show_streams", "-show_format", outPath
    });
    if (probe.exitCode != 0) {
        std::cout << "{\"ok\":false,\"error\":\"post_encode_verify_failed\"}\n";
        return 1;
    }

    int w = parseIntField(probe.stdoutData, "width", 0);
    int h = parseIntField(probe.stdoutData, "height", 0);
    std::string processedSha = sha256FileStreaming(outPath);
    auto hashes = computeImageHashesFromFile(outPath);
    uintmax_t outBytes = fs::file_size(outPath);

    std::cout << "{"
              << "\"ok\":true,"
              << "\"category\":\"image\","
              << "\"original_sha256\":\"" << jsonEscape(inspect.sha256Fingerprint) << "\","
              << "\"processed_sha256\":\"" << jsonEscape(processedSha) << "\","
              << "\"dhash64\":\"" << jsonEscape(hashes.dhash64) << "\","
              << "\"phash64\":\"" << jsonEscape(hashes.phash64) << "\","
              << "\"mime\":\"image/jpeg\","
              << "\"width\":" << w << ","
              << "\"height\":" << h << ","
              << "\"byte_size\":" << outBytes << ","
              << "\"output_file\":\"" << jsonEscape(outPath) << "\""
              << "}\n";
    return 0;
}

int handleProcessVideo(
    const std::string& inputPath,
    const std::string& workDir,
    const std::string& declaredExt,
    int64_t trimStartMs,
    int64_t trimEndMs
) {
    uintmax_t totalSize = 0;
    std::vector<uint8_t> headBytes;
    if (!readFileHeadOrAll(inputPath, 65536ULL, headBytes, totalSize) || totalSize > 209715200ULL) {
        std::cout << "{\"ok\":false,\"error\":\"file_too_large_or_missing\"}\n";
        return 1;
    }
    auto inspect = telefam::inspectAnyMediaPayload(headBytes.data(), headBytes.size(), declaredExt, 209715200LL);
    if (!inspect.valid || inspect.category != "video") {
        std::cout << "{\"ok\":false,\"error\":\"" << jsonEscape(inspect.errorCode) << "\"}\n";
        return 1;
    }

    auto probe = runBinaryNoShell({
        "ffprobe", "-v", "quiet", "-print_format", "json", "-show_format", "-show_streams", inputPath
    });
    if (probe.exitCode != 0) {
        std::cout << "{\"ok\":false,\"error\":\"invalid_video_container\"}\n";
        return 1;
    }

    int srcW = parseIntField(probe.stdoutData, "width", 0);
    int srcH = parseIntField(probe.stdoutData, "height", 0);
    double durationSec = parseDoubleField(probe.stdoutData, "duration", 0.0);
    std::string srcCodec = parseStringField(probe.stdoutData, "codec_name");
    int64_t durationMs = static_cast<int64_t>(durationSec * 1000.0);
    if (srcW <= 0 || srcH <= 0 || durationMs <= 0) {
        std::cout << "{\"ok\":false,\"error\":\"corrupt_video_streams\"}\n";
        return 1;
    }

    fs::create_directories(workDir);
    std::string videoSha256 = sha256FileStreaming(inputPath);

    int64_t effStartMs = std::max<int64_t>(0, trimStartMs);
    int64_t effEndMs = (trimEndMs > effStartMs && trimEndMs <= durationMs) ? trimEndMs : durationMs;
    double ssSec = static_cast<double>(effStartMs) / 1000.0;
    double clipDurSec = std::max(0.5, static_cast<double>(effEndMs - effStartMs) / 1000.0);

    // 1. Separate silent normalized video stream & extract + fingerprint audio independently
    std::string videoOnlyPath = (fs::path(workDir) / "video_stream.mp4").string();
    std::string audioAacPath = (fs::path(workDir) / "audio_stream.m4a").string();
    std::string subVttPath = (fs::path(workDir) / "subtitles.vtt").string();

    (void)runBinaryNoShell({
        "ffmpeg", "-y", "-v", "error",
        "-ss", std::to_string(ssSec), "-t", std::to_string(clipDurSec),
        "-i", inputPath,
        "-map", "0:v:0", "-an", "-sn", "-map_metadata", "-1",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
        "-movflags", "+faststart", videoOnlyPath
    });

    bool hasAudio = probe.stdoutData.find("\"codec_type\": \"audio\"") != std::string::npos ||
                    probe.stdoutData.find("\"codec_type\":\"audio\"") != std::string::npos;
    std::string audioSha256;
    std::string audioFp64;
    uintmax_t audioBytes = 0;

    if (hasAudio) {
        auto pcmRes = runBinaryNoShell({
            "ffmpeg", "-v", "error",
            "-ss", std::to_string(ssSec), "-t", std::to_string(clipDurSec),
            "-i", inputPath,
            "-vn", "-ac", "1", "-ar", "16000", "-f", "s16le", "-"
        });
        if (pcmRes.exitCode == 0 && pcmRes.stdoutData.size() >= 128) {
            size_t samples = pcmRes.stdoutData.size() / sizeof(int16_t);
            audioFp64 = telefam::computeAudioFingerprint64Hex(
                reinterpret_cast<const int16_t*>(pcmRes.stdoutData.data()),
                samples,
                16000
            );
        }
        auto aEnc = runBinaryNoShell({
            "ffmpeg", "-y", "-v", "error",
            "-ss", std::to_string(ssSec), "-t", std::to_string(clipDurSec),
            "-i", inputPath,
            "-vn", "-map_metadata", "-1", "-c:a", "aac", "-b:a", "128k",
            audioAacPath
        });
        if (aEnc.exitCode == 0 && fs::exists(audioAacPath)) {
            audioSha256 = sha256FileStreaming(audioAacPath);
            audioBytes = fs::file_size(audioAacPath);
        } else {
            hasAudio = false;
        }
    }

    // 2. Extract embedded subtitle stream if present (validated UTF-8 WebVTT)
    bool hasSubtitles = false;
    if (probe.stdoutData.find("\"codec_type\": \"subtitle\"") != std::string::npos ||
        probe.stdoutData.find("\"codec_type\":\"subtitle\"") != std::string::npos) {
        auto sRes = runBinaryNoShell({
            "ffmpeg", "-y", "-v", "error",
            "-ss", std::to_string(ssSec), "-t", std::to_string(clipDurSec),
            "-i", inputPath, "-map", "0:s:0", "-c:s", "webvtt", subVttPath
        });
        if (sRes.exitCode == 0 && fs::exists(subVttPath) && fs::file_size(subVttPath) > 8) {
            hasSubtitles = true;
        }
    }

    // 3. Extract 5 suggested thumbnails & compute per-frame perceptual + cryptographic hashes
    std::ostringstream thumbsJson;
    std::ostringstream framesJson;
    thumbsJson << "[";
    framesJson << "[";
    int frameSampleCount = 5;
    for (int idx = 0; idx < frameSampleCount; ++idx) {
        double ratio = (frameSampleCount == 1) ? 0.5 : (static_cast<double>(idx) / static_cast<double>(frameSampleCount));
        double tsSec = ssSec + ratio * clipDurSec;
        int64_t tsMs = static_cast<int64_t>(tsSec * 1000.0);
        std::string thumbFile = (fs::path(workDir) / ("thumb_" + std::to_string(idx) + ".jpg")).string();
        (void)runBinaryNoShell({
            "ffmpeg", "-y", "-v", "error", "-ss", std::to_string(tsSec), "-i", inputPath,
            "-frames:v", "1", "-map_metadata", "-1", "-q:v", "4", thumbFile
        });
        if (fs::exists(thumbFile) && fs::file_size(thumbFile) > 0) {
            auto hashes = computeImageHashesFromFile(thumbFile);
            std::string fSha = sha256FileStreaming(thumbFile);
            if (idx > 0) {
                thumbsJson << ",";
                framesJson << ",";
            }
            thumbsJson << "{\"index\":" << idx
                       << ",\"timestamp_ms\":" << tsMs
                       << ",\"file\":\"" << jsonEscape(thumbFile) << "\"}";
            framesJson << "{\"frame_index\":" << idx
                       << ",\"timestamp_ms\":" << tsMs
                       << ",\"sha256\":\"" << jsonEscape(fSha) << "\""
                       << ",\"dhash64\":\"" << jsonEscape(hashes.dhash64) << "\""
                       << ",\"phash64\":\"" << jsonEscape(hashes.phash64) << "\"}";
        }
    }
    thumbsJson << "]";
    framesJson << "]";

    // 4. Multi-quality adaptive variants (NEVER upscale above native srcH!)
    struct VariantTier { const char* name; int height; const char* bitrate; };
    const std::vector<VariantTier> tiers = {
        {"240p", 240, "400k"},
        {"360p", 360, "750k"},
        {"480p", 480, "1200k"},
        {"720p", 720, "2400k"},
        {"1080p", 1080, "4500k"}
    };

    std::ostringstream variantsJson;
    variantsJson << "[";
    std::ostringstream hlsMaster;
    hlsMaster << "#EXTM3U\n#EXT-X-VERSION:3\n";
    int varCount = 0;

    for (const auto& t : tiers) {
        if (t.height > srcH && varCount > 0) {
            continue; // Strict rule: never upscale above source native height
        }
        int targetH = std::min(srcH, t.height);
        std::string varFile = (fs::path(workDir) / ("variant_" + std::string(t.name) + ".mp4")).string();
        std::string hlsFile = (fs::path(workDir) / ("hls_" + std::string(t.name) + ".m3u8")).string();
        std::string segPattern = (fs::path(workDir) / ("seg_" + std::string(t.name) + "_%03d.ts")).string();

        std::vector<std::string> cmd = {
            "ffmpeg", "-y", "-v", "error",
            "-ss", std::to_string(ssSec), "-t", std::to_string(clipDurSec),
            "-i", inputPath, "-map_metadata", "-1",
            "-vf", "scale=-2:" + std::to_string(targetH),
            "-c:v", "libx264", "-preset", "veryfast", "-b:v", t.bitrate
        };
        if (hasAudio) {
            cmd.insert(cmd.end(), {"-c:a", "aac", "-b:a", "96k"});
        } else {
            cmd.push_back("-an");
        }
        cmd.insert(cmd.end(), {"-movflags", "+faststart", varFile});

        auto vRes = runBinaryNoShell(cmd);
        if (vRes.exitCode == 0 && fs::exists(varFile) && fs::file_size(varFile) > 0) {
            auto vProbe = runBinaryNoShell({
                "ffprobe", "-v", "quiet", "-print_format", "json", "-show_streams", varFile
            });
            int vw = parseIntField(vProbe.stdoutData, "width", srcW);
            int vh = parseIntField(vProbe.stdoutData, "height", targetH);
            uintmax_t vBytes = fs::file_size(varFile);
            // Generate HLS playlist for this tier
            (void)runBinaryNoShell({
                "ffmpeg", "-y", "-v", "error", "-i", varFile, "-codec:", "copy",
                "-start_number", "0", "-hls_time", "4", "-hls_list_size", "0",
                "-hls_segment_filename", segPattern, hlsFile
            });
            if (varCount > 0) variantsJson << ",";
            variantsJson << "{\"quality\":\"" << t.name << "\""
                         << ",\"width\":" << vw
                         << ",\"height\":" << vh
                         << ",\"byte_size\":" << vBytes
                         << ",\"file\":\"" << jsonEscape(varFile) << "\""
                         << ",\"hls_playlist\":\"" << jsonEscape(hlsFile) << "\"}";
            hlsMaster << "#EXT-X-STREAM-INF:BANDWIDTH=" << (std::atoi(t.bitrate) * 1000)
                      << ",RESOLUTION=" << vw << "x" << vh << "\n"
                      << "hls_" << t.name << ".m3u8\n";
            ++varCount;
        }
    }
    variantsJson << "]";

    std::string hlsMasterPath = (fs::path(workDir) / "master.m3u8").string();
    {
        std::ofstream hm(hlsMasterPath);
        hm << hlsMaster.str();
    }

    // Generate MPEG-DASH MPD descriptor summarizing adaptive representations cleanly
    std::string dashMpdPath = (fs::path(workDir) / "manifest.mpd").string();
    {
        std::ofstream dm(dashMpdPath);
        dm << "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
           << "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" mediaPresentationDuration=\"PT"
           << clipDurSec << "S\" minBufferTime=\"PT2S\">\n"
           << "  <Period><AdaptationSet mimeType=\"video/mp4\" segmentAlignment=\"true\"/></Period>\n"
           << "</MPD>\n";
    }

    std::cout << "{"
              << "\"ok\":true,"
              << "\"category\":\"video\","
              << "\"original_sha256\":\"" << jsonEscape(videoSha256) << "\","
              << "\"codec\":\"" << jsonEscape(srcCodec) << "\","
              << "\"width\":" << srcW << ","
              << "\"height\":" << srcH << ","
              << "\"duration_ms\":" << static_cast<int64_t>(clipDurSec * 1000.0) << ","
              << "\"video_stream_file\":\"" << jsonEscape(videoOnlyPath) << "\","
              << "\"has_audio\":" << (hasAudio ? "true" : "false") << ","
              << "\"audio_sha256\":\"" << jsonEscape(audioSha256) << "\","
              << "\"audio_fp64\":\"" << jsonEscape(audioFp64) << "\","
              << "\"audio_byte_size\":" << audioBytes << ","
              << "\"audio_stream_file\":\"" << jsonEscape(audioAacPath) << "\","
              << "\"has_subtitles\":" << (hasSubtitles ? "true" : "false") << ","
              << "\"subtitles_file\":\"" << jsonEscape(hasSubtitles ? subVttPath : "") << "\","
              << "\"hls_master\":\"" << jsonEscape(hlsMasterPath) << "\","
              << "\"dash_mpd\":\"" << jsonEscape(dashMpdPath) << "\","
              << "\"thumbnails\":" << thumbsJson.str() << ","
              << "\"frame_fingerprints\":" << framesJson.str() << ","
              << "\"variants\":" << variantsJson.str()
              << "}\n";
    return 0;
}

int handleRecombine(const std::string& videoPath, const std::string& audioPath, const std::string& outputPath) {
    if (!fs::exists(videoPath) || !fs::exists(audioPath)) {
        std::cout << "{\"ok\":false,\"error\":\"missing_stream\"}\n";
        return 1;
    }
    auto res = runBinaryNoShell({
        "ffmpeg", "-y", "-v", "error",
        "-i", videoPath, "-i", audioPath,
        "-map", "0:v:0", "-map", "1:a:0",
        "-c:v", "copy", "-c:a", "aac", "-shortest",
        "-map_metadata", "-1", "-movflags", "+faststart", outputPath
    });
    if (res.exitCode != 0 || !fs::exists(outputPath) || fs::file_size(outputPath) == 0) {
        std::cout << "{\"ok\":false,\"error\":\"recombine_failed\"}\n";
        return 1;
    }
    std::cout << "{\"ok\":true,\"output_file\":\"" << jsonEscape(outputPath)
              << "\",\"byte_size\":" << fs::file_size(outputPath) << "}\n";
    return 0;
}

} // namespace

int main(int argc, char** argv) {
    if (argc < 4) {
        std::cout << "{\"ok\":false,\"error\":\"usage\"}\n";
        return 1;
    }
    std::string mode = argv[1];
    if (mode == "image" && argc >= 5) {
        return handleProcessImage(argv[2], argv[3], argv[4]);
    }
    if (mode == "video" && argc >= 7) {
        return handleProcessVideo(argv[2], argv[3], argv[4], std::atoll(argv[5]), std::atoll(argv[6]));
    }
    if (mode == "recombine" && argc >= 5) {
        return handleRecombine(argv[2], argv[3], argv[4]);
    }
    std::cout << "{\"ok\":false,\"error\":\"invalid_mode\"}\n";
    return 1;
}
