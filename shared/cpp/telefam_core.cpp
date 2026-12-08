#include "telefam_core.hpp"

#include <algorithm>
#include <array>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <unordered_map>

namespace telefam {

namespace {

std::string toUpperAscii(std::string s) {
    for (char& c : s) {
        c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    }
    return s;
}

std::string toLowerAscii(std::string s) {
    for (char& c : s) {
        c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    }
    return s;
}

std::string digitsOnly(const std::string& input) {
    std::string out;
    out.reserve(input.size());
    for (unsigned char c : input) {
        if (std::isdigit(c)) {
            out.push_back(static_cast<char>(c));
        }
    }
    return out;
}

// FIPS 180-4 SHA-256 implementation (zero external dependencies)
class Sha256 {
public:
    Sha256() { reset(); }

    void reset() {
        state_ = {0x6a09e667U, 0xbb67ae85U, 0x3c6ef372U, 0xa54ff53aU,
                  0x510e527fU, 0x9b05688cU, 0x1f83d9abU, 0x5be0cd19U};
        bitLen_ = 0;
        bufferLen_ = 0;
    }

    void update(const uint8_t* data, size_t len) {
        for (size_t i = 0; i < len; ++i) {
            buffer_[bufferLen_++] = data[i];
            if (bufferLen_ == 64) {
                transform(buffer_.data());
                bitLen_ += 512;
                bufferLen_ = 0;
            }
        }
    }

    std::array<uint8_t, 32> digest() {
        size_t i = bufferLen_;
        if (bufferLen_ < 56) {
            buffer_[i++] = 0x80;
            while (i < 56) buffer_[i++] = 0x00;
        } else {
            buffer_[i++] = 0x80;
            while (i < 64) buffer_[i++] = 0x00;
            transform(buffer_.data());
            std::memset(buffer_.data(), 0, 56);
        }
        bitLen_ += static_cast<uint64_t>(bufferLen_) * 8ULL;
        for (int j = 0; j < 8; ++j) {
            buffer_[63 - j] = static_cast<uint8_t>((bitLen_ >> (j * 8)) & 0xFFU);
        }
        transform(buffer_.data());

        std::array<uint8_t, 32> out{};
        for (int j = 0; j < 8; ++j) {
            out[j * 4 + 0] = static_cast<uint8_t>((state_[j] >> 24) & 0xFFU);
            out[j * 4 + 1] = static_cast<uint8_t>((state_[j] >> 16) & 0xFFU);
            out[j * 4 + 2] = static_cast<uint8_t>((state_[j] >> 8) & 0xFFU);
            out[j * 4 + 3] = static_cast<uint8_t>(state_[j] & 0xFFU);
        }
        return out;
    }

private:
    static inline uint32_t rotr(uint32_t x, uint32_t n) { return (x >> n) | (x << (32 - n)); }

    void transform(const uint8_t block[64]) {
        static constexpr uint32_t k[64] = {
            0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
            0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
            0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
            0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
        };

        uint32_t m[64];
        for (int i = 0; i < 16; ++i) {
            m[i] = (static_cast<uint32_t>(block[i * 4]) << 24) |
                   (static_cast<uint32_t>(block[i * 4 + 1]) << 16) |
                   (static_cast<uint32_t>(block[i * 4 + 2]) << 8) |
                   static_cast<uint32_t>(block[i * 4 + 3]);
        }
        for (int i = 16; i < 64; ++i) {
            uint32_t s0 = rotr(m[i - 15], 7) ^ rotr(m[i - 15], 18) ^ (m[i - 15] >> 3);
            uint32_t s1 = rotr(m[i - 2], 17) ^ rotr(m[i - 2], 19) ^ (m[i - 2] >> 10);
            m[i] = m[i - 16] + s0 + m[i - 7] + s1;
        }

        uint32_t a = state_[0], b = state_[1], c = state_[2], d = state_[3];
        uint32_t e = state_[4], f = state_[5], g = state_[6], h = state_[7];

        for (int i = 0; i < 64; ++i) {
            uint32_t S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            uint32_t ch = (e & f) ^ ((~e) & g);
            uint32_t temp1 = h + S1 + ch + k[i] + m[i];
            uint32_t S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
            uint32_t temp2 = S0 + maj;

            h = g; g = f; f = e; e = d + temp1;
            d = c; c = b; b = a; a = temp1 + temp2;
        }

        state_[0] += a; state_[1] += b; state_[2] += c; state_[3] += d;
        state_[4] += e; state_[5] += f; state_[6] += g; state_[7] += h;
    }

    std::array<uint32_t, 8> state_{};
    uint64_t bitLen_ = 0;
    std::array<uint8_t, 64> buffer_{};
    size_t bufferLen_ = 0;
};

std::string bytesToHex(const uint8_t* data, size_t len) {
    static constexpr char hexChars[] = "0123456789abcdef";
    std::string out;
    out.reserve(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out.push_back(hexChars[(data[i] >> 4) & 0xF]);
        out.push_back(hexChars[data[i] & 0xF]);
    }
    return out;
}

std::string makeFlagEmoji(const std::string& iso2) {
    if (iso2.size() != 2) return "";
    auto appendCodePoint = [](std::string& out, uint32_t cp) {
        out.push_back(static_cast<char>(0xF0 | ((cp >> 18) & 0x07)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    };
    std::string up = toUpperAscii(iso2);
    std::string flag;
    appendCodePoint(flag, 0x1F1E6U + static_cast<uint32_t>(up[0] - 'A'));
    appendCodePoint(flag, 0x1F1E6U + static_cast<uint32_t>(up[1] - 'A'));
    return flag;
}

CountryEntry c(const char* iso, const char* dial, const char* name, int minD = 7, int maxD = 12) {
    return CountryEntry{iso, dial, name, makeFlagEmoji(iso), minD, maxD};
}

} // namespace

const std::vector<CountryEntry>& getAllCountries() {
    static const std::vector<CountryEntry> countries = {
        c("AF", "+93", "Afghanistan", 9, 9),
        c("AL", "+355", "Albania", 8, 9),
        c("DZ", "+213", "Algeria", 9, 9),
        c("AS", "+1684", "American Samoa", 7, 10),
        c("AD", "+376", "Andorra", 6, 9),
        c("AO", "+244", "Angola", 9, 9),
        c("AI", "+1264", "Anguilla", 7, 10),
        c("AG", "+1268", "Antigua and Barbuda", 7, 10),
        c("AR", "+54", "Argentina", 10, 11),
        c("AM", "+374", "Armenia", 8, 8),
        c("AW", "+297", "Aruba", 7, 7),
        c("AU", "+61", "Australia", 9, 9),
        c("AT", "+43", "Austria", 7, 13),
        c("AZ", "+994", "Azerbaijan", 9, 9),
        c("BS", "+1242", "Bahamas", 7, 10),
        c("BH", "+973", "Bahrain", 8, 8),
        c("BD", "+880", "Bangladesh", 10, 10),
        c("BB", "+1246", "Barbados", 7, 10),
        c("BY", "+375", "Belarus", 9, 9),
        c("BE", "+32", "Belgium", 8, 9),
        c("BZ", "+501", "Belize", 7, 7),
        c("BJ", "+229", "Benin", 8, 10),
        c("BM", "+1441", "Bermuda", 7, 10),
        c("BT", "+975", "Bhutan", 8, 8),
        c("BO", "+591", "Bolivia", 8, 8),
        c("BA", "+387", "Bosnia and Herzegovina", 8, 9),
        c("BW", "+267", "Botswana", 7, 8),
        c("BR", "+55", "Brazil", 10, 11),
        c("IO", "+246", "British Indian Ocean Territory", 7, 7),
        c("VG", "+1284", "British Virgin Islands", 7, 10),
        c("BN", "+673", "Brunei", 7, 7),
        c("BG", "+359", "Bulgaria", 8, 9),
        c("BF", "+226", "Burkina Faso", 8, 8),
        c("BI", "+257", "Burundi", 8, 8),
        c("KH", "+855", "Cambodia", 8, 9),
        c("CM", "+237", "Cameroon", 9, 9),
        c("CA", "+1", "Canada", 10, 10),
        c("CV", "+238", "Cape Verde", 7, 7),
        c("KY", "+1345", "Cayman Islands", 7, 10),
        c("CF", "+236", "Central African Republic", 8, 8),
        c("TD", "+235", "Chad", 8, 8),
        c("CL", "+56", "Chile", 9, 9),
        c("CN", "+86", "China", 11, 11),
        c("CO", "+57", "Colombia", 10, 10),
        c("KM", "+269", "Comoros", 7, 7),
        c("CG", "+242", "Congo", 9, 9),
        c("CD", "+243", "Congo (DRC)", 9, 9),
        c("CK", "+682", "Cook Islands", 5, 5),
        c("CR", "+506", "Costa Rica", 8, 8),
        c("CI", "+225", "Cote d'Ivoire", 8, 10),
        c("HR", "+385", "Croatia", 8, 9),
        c("CU", "+53", "Cuba", 8, 8),
        c("CW", "+599", "Curacao", 7, 8),
        c("CY", "+357", "Cyprus", 8, 8),
        c("CZ", "+420", "Czech Republic", 9, 9),
        c("DK", "+45", "Denmark", 8, 8),
        c("DJ", "+253", "Djibouti", 8, 8),
        c("DM", "+1767", "Dominica", 7, 10),
        c("DO", "+1809", "Dominican Republic", 7, 10),
        c("EC", "+593", "Ecuador", 9, 9),
        c("EG", "+20", "Egypt", 9, 10),
        c("SV", "+503", "El Salvador", 8, 8),
        c("GQ", "+240", "Equatorial Guinea", 9, 9),
        c("ER", "+291", "Eritrea", 7, 7),
        c("EE", "+372", "Estonia", 7, 8),
        c("SZ", "+268", "Eswatini", 8, 8),
        c("ET", "+251", "Ethiopia", 9, 9),
        c("FJ", "+679", "Fiji", 7, 7),
        c("FI", "+358", "Finland", 6, 12),
        c("FR", "+33", "France", 9, 9),
        c("GF", "+594", "French Guiana", 9, 9),
        c("PF", "+689", "French Polynesia", 6, 8),
        c("GA", "+241", "Gabon", 7, 8),
        c("GM", "+220", "Gambia", 7, 7),
        c("GE", "+995", "Georgia", 9, 9),
        c("DE", "+49", "Germany", 6, 13),
        c("GH", "+233", "Ghana", 9, 9),
        c("GI", "+350", "Gibraltar", 8, 8),
        c("GR", "+30", "Greece", 10, 10),
        c("GL", "+299", "Greenland", 6, 6),
        c("GD", "+1473", "Grenada", 7, 10),
        c("GP", "+590", "Guadeloupe", 9, 9),
        c("GU", "+1671", "Guam", 7, 10),
        c("GT", "+502", "Guatemala", 8, 8),
        c("GN", "+224", "Guinea", 8, 9),
        c("GW", "+245", "Guinea-Bissau", 7, 9),
        c("GY", "+592", "Guyana", 7, 7),
        c("HT", "+509", "Haiti", 8, 8),
        c("HN", "+504", "Honduras", 8, 8),
        c("HK", "+852", "Hong Kong", 8, 8),
        c("HU", "+36", "Hungary", 8, 9),
        c("IS", "+354", "Iceland", 7, 9),
        c("IN", "+91", "India", 10, 10),
        c("ID", "+62", "Indonesia", 9, 12),
        c("IR", "+98", "Iran", 10, 10),
        c("IQ", "+964", "Iraq", 10, 10),
        c("IE", "+353", "Ireland", 7, 10),
        c("IL", "+972", "Israel", 9, 9),
        c("IT", "+39", "Italy", 8, 11),
        c("JM", "+1876", "Jamaica", 7, 10),
        c("JP", "+81", "Japan", 9, 10),
        c("JO", "+962", "Jordan", 9, 9),
        c("KZ", "+7", "Kazakhstan", 10, 10),
        c("KE", "+254", "Kenya", 9, 9),
        c("KI", "+686", "Kiribati", 5, 8),
        c("KW", "+965", "Kuwait", 8, 8),
        c("KG", "+996", "Kyrgyzstan", 9, 9),
        c("LA", "+856", "Laos", 8, 10),
        c("LV", "+371", "Latvia", 8, 8),
        c("LB", "+961", "Lebanon", 7, 8),
        c("LS", "+266", "Lesotho", 8, 8),
        c("LR", "+231", "Liberia", 7, 9),
        c("LY", "+218", "Libya", 9, 10),
        c("LI", "+423", "Liechtenstein", 7, 9),
        c("LT", "+370", "Lithuania", 8, 8),
        c("LU", "+352", "Luxembourg", 6, 11),
        c("MO", "+853", "Macau", 8, 8),
        c("MG", "+261", "Madagascar", 9, 9),
        c("MW", "+265", "Malawi", 7, 9),
        c("MY", "+60", "Malaysia", 9, 10),
        c("MV", "+960", "Maldives", 7, 7),
        c("ML", "+223", "Mali", 8, 8),
        c("MT", "+356", "Malta", 8, 8),
        c("MH", "+692", "Marshall Islands", 7, 7),
        c("MQ", "+596", "Martinique", 9, 9),
        c("MR", "+222", "Mauritania", 8, 8),
        c("MU", "+230", "Mauritius", 7, 8),
        c("MX", "+52", "Mexico", 10, 10),
        c("FM", "+691", "Micronesia", 7, 7),
        c("MD", "+373", "Moldova", 8, 8),
        c("MC", "+377", "Monaco", 8, 9),
        c("MN", "+976", "Mongolia", 8, 8),
        c("ME", "+382", "Montenegro", 8, 8),
        c("MS", "+1664", "Montserrat", 7, 10),
        c("MA", "+212", "Morocco", 9, 9),
        c("MZ", "+258", "Mozambique", 8, 9),
        c("MM", "+95", "Myanmar", 7, 10),
        c("NA", "+264", "Namibia", 7, 9),
        c("NR", "+674", "Nauru", 7, 7),
        c("NP", "+977", "Nepal", 10, 10),
        c("NL", "+31", "Netherlands", 9, 9),
        c("NC", "+687", "New Caledonia", 6, 6),
        c("NZ", "+64", "New Zealand", 8, 10),
        c("NI", "+505", "Nicaragua", 8, 8),
        c("NE", "+227", "Niger", 8, 8),
        c("NG", "+234", "Nigeria", 10, 10),
        c("KP", "+850", "North Korea", 8, 10),
        c("MK", "+389", "North Macedonia", 8, 8),
        c("NO", "+47", "Norway", 8, 8),
        c("OM", "+968", "Oman", 8, 8),
        c("PK", "+92", "Pakistan", 10, 10),
        c("PW", "+680", "Palau", 7, 7),
        c("PS", "+970", "Palestine", 9, 9),
        c("PA", "+507", "Panama", 7, 8),
        c("PG", "+675", "Papua New Guinea", 7, 8),
        c("PY", "+595", "Paraguay", 9, 9),
        c("PE", "+51", "Peru", 9, 9),
        c("PH", "+63", "Philippines", 10, 10),
        c("PL", "+48", "Poland", 9, 9),
        c("PT", "+351", "Portugal", 9, 9),
        c("PR", "+1787", "Puerto Rico", 7, 10),
        c("QA", "+974", "Qatar", 8, 8),
        c("RE", "+262", "Reunion", 9, 9),
        c("RO", "+40", "Romania", 9, 9),
        c("RU", "+7", "Russia", 10, 10),
        c("RW", "+250", "Rwanda", 9, 9),
        c("KN", "+1869", "Saint Kitts and Nevis", 7, 10),
        c("LC", "+1758", "Saint Lucia", 7, 10),
        c("VC", "+1784", "Saint Vincent and the Grenadines", 7, 10),
        c("WS", "+685", "Samoa", 5, 7),
        c("SM", "+378", "San Marino", 6, 10),
        c("ST", "+239", "Sao Tome and Principe", 7, 7),
        c("SA", "+966", "Saudi Arabia", 9, 9),
        c("SN", "+221", "Senegal", 9, 9),
        c("RS", "+381", "Serbia", 8, 10),
        c("SC", "+248", "Seychelles", 7, 7),
        c("SL", "+232", "Sierra Leone", 8, 8),
        c("SG", "+65", "Singapore", 8, 8),
        c("SX", "+1721", "Sint Maarten", 7, 10),
        c("SK", "+421", "Slovakia", 9, 9),
        c("SI", "+386", "Slovenia", 8, 8),
        c("SB", "+677", "Solomon Islands", 5, 7),
        c("SO", "+252", "Somalia", 7, 9),
        c("ZA", "+27", "South Africa", 9, 9),
        c("KR", "+82", "South Korea", 9, 11),
        c("SS", "+211", "South Sudan", 9, 9),
        c("ES", "+34", "Spain", 9, 9),
        c("LK", "+94", "Sri Lanka", 9, 9),
        c("SD", "+249", "Sudan", 9, 9),
        c("SR", "+597", "Suriname", 6, 7),
        c("SE", "+46", "Sweden", 7, 10),
        c("CH", "+41", "Switzerland", 9, 9),
        c("SY", "+963", "Syria", 8, 9),
        c("TW", "+886", "Taiwan", 9, 9),
        c("TJ", "+992", "Tajikistan", 9, 9),
        c("TZ", "+255", "Tanzania", 9, 9),
        c("TH", "+66", "Thailand", 8, 9),
        c("TL", "+670", "Timor-Leste", 7, 8),
        c("TG", "+228", "Togo", 8, 8),
        c("TO", "+676", "Tonga", 5, 7),
        c("TT", "+1868", "Trinidad and Tobago", 7, 10),
        c("TN", "+216", "Tunisia", 8, 8),
        c("TR", "+90", "Turkey", 10, 10),
        c("TM", "+993", "Turkmenistan", 8, 8),
        c("TC", "+1649", "Turks and Caicos Islands", 7, 10),
        c("TV", "+688", "Tuvalu", 5, 6),
        c("UG", "+256", "Uganda", 9, 9),
        c("UA", "+380", "Ukraine", 9, 9),
        c("AE", "+971", "United Arab Emirates", 9, 9),
        c("GB", "+44", "United Kingdom", 9, 10),
        c("US", "+1", "United States", 10, 10),
        c("UY", "+598", "Uruguay", 8, 9),
        c("UZ", "+998", "Uzbekistan", 9, 9),
        c("VU", "+678", "Vanuatu", 5, 7),
        c("VA", "+379", "Vatican City", 6, 10),
        c("VE", "+58", "Venezuela", 10, 10),
        c("VN", "+84", "Vietnam", 9, 10),
        c("YE", "+967", "Yemen", 9, 9),
        c("ZM", "+260", "Zambia", 9, 9),
        c("ZW", "+263", "Zimbabwe", 9, 9)
    };
    return countries;
}

CountryEntry findCountryByIso(const std::string& iso2) {
    std::string target = toUpperAscii(iso2);
    for (const auto& entry : getAllCountries()) {
        if (entry.iso2 == target) return entry;
    }
    return findCountryByIso("KE");
}

std::vector<CountryEntry> searchCountries(const std::string& query) {
    const auto& all = getAllCountries();
    if (query.empty()) return all;
    std::string q = toLowerAscii(query);
    std::string qDigits = digitsOnly(query);
    std::vector<CountryEntry> result;
    for (const auto& entry : all) {
        std::string nameLower = toLowerAscii(entry.name);
        std::string isoLower = toLowerAscii(entry.iso2);
        std::string dialLower = toLowerAscii(entry.dialCode);
        if (nameLower.find(q) != std::string::npos ||
            isoLower == q ||
            dialLower.find(q) != std::string::npos ||
            (!qDigits.empty() && entry.dialCode.find(qDigits) != std::string::npos)) {
            result.push_back(entry);
        }
    }
    return result;
}

std::string inferCountryIsoFromSignals(
    const std::string& networkCountryIso,
    const std::string& simCountryIso,
    const std::string& localeCountryIso,
    const std::string& timezoneId
) {
    auto isValidIso = [](const std::string& code) -> std::string {
        std::string up = toUpperAscii(code);
        if (up.size() != 2) return "";
        for (const auto& entry : getAllCountries()) {
            if (entry.iso2 == up) return up;
        }
        return "";
    };

    if (auto net = isValidIso(networkCountryIso); !net.empty()) return net;
    if (auto sim = isValidIso(simCountryIso); !sim.empty()) return sim;

    static const std::unordered_map<std::string, std::string> tzMap = {
        {"Africa/Nairobi", "KE"}, {"Africa/Kampala", "UG"}, {"Africa/Dar_es_Salaam", "TZ"},
        {"Africa/Kigali", "RW"}, {"Africa/Lagos", "NG"}, {"Africa/Accra", "GH"},
        {"Africa/Johannesburg", "ZA"}, {"Africa/Cairo", "EG"}, {"Africa/Addis_Ababa", "ET"},
        {"Africa/Casablanca", "MA"}, {"Africa/Algiers", "DZ"}, {"Africa/Tunis", "TN"},
        {"America/New_York", "US"}, {"America/Chicago", "US"}, {"America/Denver", "US"},
        {"America/Los_Angeles", "US"}, {"America/Phoenix", "US"}, {"America/Anchorage", "US"},
        {"Pacific/Honolulu", "US"}, {"America/Toronto", "CA"}, {"America/Vancouver", "CA"},
        {"America/Mexico_City", "MX"}, {"America/Sao_Paulo", "BR"}, {"America/Argentina/Buenos_Aires", "AR"},
        {"America/Bogota", "CO"}, {"America/Lima", "PE"}, {"America/Santiago", "CL"},
        {"Europe/London", "GB"}, {"Europe/Dublin", "IE"}, {"Europe/Paris", "FR"},
        {"Europe/Berlin", "DE"}, {"Europe/Madrid", "ES"}, {"Europe/Rome", "IT"},
        {"Europe/Amsterdam", "NL"}, {"Europe/Brussels", "BE"}, {"Europe/Zurich", "CH"},
        {"Europe/Stockholm", "SE"}, {"Europe/Oslo", "NO"}, {"Europe/Copenhagen", "DK"},
        {"Europe/Helsinki", "FI"}, {"Europe/Warsaw", "PL"}, {"Europe/Lisbon", "PT"},
        {"Europe/Athens", "GR"}, {"Europe/Istanbul", "TR"}, {"Europe/Bucharest", "RO"},
        {"Europe/Kyiv", "UA"}, {"Europe/Moscow", "RU"},
        {"Asia/Dubai", "AE"}, {"Asia/Riyadh", "SA"}, {"Asia/Doha", "QA"},
        {"Asia/Kuwait", "KW"}, {"Asia/Jerusalem", "IL"}, {"Asia/Karachi", "PK"},
        {"Asia/Kolkata", "IN"}, {"Asia/Calcutta", "IN"}, {"Asia/Dhaka", "BD"},
        {"Asia/Colombo", "LK"}, {"Asia/Kathmandu", "NP"}, {"Asia/Bangkok", "TH"},
        {"Asia/Jakarta", "ID"}, {"Asia/Kuala_Lumpur", "MY"}, {"Asia/Singapore", "SG"},
        {"Asia/Manila", "PH"}, {"Asia/Ho_Chi_Minh", "VN"}, {"Asia/Shanghai", "CN"},
        {"Asia/Hong_Kong", "HK"}, {"Asia/Taipei", "TW"}, {"Asia/Tokyo", "JP"},
        {"Asia/Seoul", "KR"}, {"Australia/Sydney", "AU"}, {"Australia/Melbourne", "AU"},
        {"Pacific/Auckland", "NZ"}
    };

    if (auto it = tzMap.find(timezoneId); it != tzMap.end()) {
        return it->second;
    }

    if (auto loc = isValidIso(localeCountryIso); !loc.empty()) return loc;
    return "KE";
}

PhoneValidationResult validateAndNormalizePhone(
    const std::string& iso2,
    const std::string& rawInput
) {
    CountryEntry country = findCountryByIso(iso2);
    std::string clean = digitsOnly(rawInput);
    std::string dialDigits = digitsOnly(country.dialCode);

    // Strip leading country dial digits if user pasted full international number
    if (!dialDigits.empty() && clean.size() > static_cast<size_t>(country.maxDigits) &&
        clean.rfind(dialDigits, 0) == 0) {
        clean = clean.substr(dialDigits.size());
    }

    // Strip trunk leading '0' for domestic-formatted numbers when length fits
    if (!clean.empty() && clean[0] == '0' && clean.size() >= 8) {
        clean = clean.substr(1);
    }

    if (clean.empty()) {
        return {false, "", "", "EMPTY_PHONE"};
    }
    if (static_cast<int>(clean.size()) < country.minDigits ||
        static_cast<int>(clean.size()) > country.maxDigits) {
        return {false, "", "", "INVALID_PHONE_LENGTH"};
    }

    std::string e164 = "+" + dialDigits + clean;
    std::string formatted = country.dialCode + " ";
    if (clean.size() >= 7) {
        formatted += clean.substr(0, 3) + " " + clean.substr(3);
    } else {
        formatted += clean;
    }

    return {true, e164, formatted, ""};
}

bool validateOtpFormat(const std::string& otp) {
    if (otp.size() != 6) return false;
    for (unsigned char c : otp) {
        if (!std::isdigit(c)) return false;
    }
    return true;
}

CooldownState evaluateCooldown(
    int64_t nowEpochSeconds,
    int64_t resendAvailableAtEpoch,
    int64_t hourlyLockUntilEpoch,
    int attemptsInWindow
) {
    if (hourlyLockUntilEpoch > nowEpochSeconds) {
        int64_t rem = hourlyLockUntilEpoch - nowEpochSeconds;
        int64_t mins = rem / 60;
        int64_t secs = rem % 60;
        char buf[16];
        std::snprintf(buf, sizeof(buf), "%02lld:%02lld",
                      static_cast<long long>(mins), static_cast<long long>(secs));
        return {true, rem, attemptsInWindow, std::string(buf)};
    }
    if (resendAvailableAtEpoch > nowEpochSeconds) {
        int64_t rem = resendAvailableAtEpoch - nowEpochSeconds;
        int64_t mins = rem / 60;
        int64_t secs = rem % 60;
        char buf[16];
        std::snprintf(buf, sizeof(buf), "%02lld:%02lld",
                      static_cast<long long>(mins), static_cast<long long>(secs));
        return {false, rem, attemptsInWindow, std::string(buf)};
    }
    return {false, 0, attemptsInWindow, "00:00"};
}

std::string sha256Hex(const std::string& input) {
    Sha256 ctx;
    if (!input.empty()) {
        ctx.update(reinterpret_cast<const uint8_t*>(input.data()), input.size());
    }
    auto d = ctx.digest();
    return bytesToHex(d.data(), d.size());
}

std::string hmacSha256Hex(const std::string& key, const std::string& message) {
    std::array<uint8_t, 64> keyBlock{};
    if (key.size() > 64) {
        Sha256 kHash;
        kHash.update(reinterpret_cast<const uint8_t*>(key.data()), key.size());
        auto d = kHash.digest();
        std::memcpy(keyBlock.data(), d.data(), 32);
    } else if (!key.empty()) {
        std::memcpy(keyBlock.data(), key.data(), key.size());
    }

    std::array<uint8_t, 64> oKeyPad{};
    std::array<uint8_t, 64> iKeyPad{};
    for (size_t i = 0; i < 64; ++i) {
        oKeyPad[i] = static_cast<uint8_t>(keyBlock[i] ^ 0x5cU);
        iKeyPad[i] = static_cast<uint8_t>(keyBlock[i] ^ 0x36U);
    }

    Sha256 inner;
    inner.update(iKeyPad.data(), 64);
    if (!message.empty()) {
        inner.update(reinterpret_cast<const uint8_t*>(message.data()), message.size());
    }
    auto innerDigest = inner.digest();

    Sha256 outer;
    outer.update(oKeyPad.data(), 64);
    outer.update(innerDigest.data(), innerDigest.size());
    auto finalDigest = outer.digest();
    return bytesToHex(finalDigest.data(), finalDigest.size());
}

bool constantTimeEquals(const std::string& a, const std::string& b) {
    if (a.size() != b.size()) return false;
    unsigned char diff = 0;
    for (size_t i = 0; i < a.size(); ++i) {
        diff |= static_cast<unsigned char>(a[i] ^ b[i]);
    }
    return diff == 0;
}

std::string deriveStableDeviceId(
    const std::string& androidOrVendorId,
    const std::string& keystoreInstallationSecret,
    const std::string& appPackageOrBundle
) {
    std::string material = appPackageOrBundle + "|" + androidOrVendorId + "|" + keystoreInstallationSecret;
    std::string digest = sha256Hex(material);
    // Format as deterministic 32-char device identifier prefixed by tfdev_
    return "tfdev_" + digest.substr(0, 32);
}

std::string buildSignedEnvelopePayload(
    const std::string& method,
    const std::string& path,
    const std::string& timestampSec,
    const std::string& nonce,
    const std::string& deviceId,
    const std::string& bodyJson
) {
    std::string bodyHash = sha256Hex(bodyJson);
    return toUpperAscii(method) + "\n" + path + "\n" + timestampSec + "\n" + nonce + "\n" + deviceId + "\n" + bodyHash;
}

std::string buildSignedEnvelopePayloadBytes(
    const std::string& method,
    const std::string& path,
    const std::string& timestampSec,
    const std::string& nonce,
    const std::string& deviceId,
    const uint8_t* bodyData,
    size_t bodyLen
) {
    std::string bodyHash = sha256HexBytes(bodyData, bodyLen);
    return toUpperAscii(method) + "\n" + path + "\n" + timestampSec + "\n" + nonce + "\n" + deviceId + "\n" + bodyHash;
}

std::string sanitizeClientError(
    bool isReleaseBuild,
    bool isNetworkUnreachable,
    int httpStatus,
    const std::string& rawMessage
) {
    if (isNetworkUnreachable) {
        return "No internet connection";
    }
    if (httpStatus == 429 ||
        rawMessage.find("rate_limit") != std::string::npos ||
        rawMessage.find("risk") != std::string::npos ||
        rawMessage.find("try_again_later") != std::string::npos) {
        return "Error has occurred, try again later";
    }
    if (isReleaseBuild) {
        return "Error has occurred, try again";
    }
    if (rawMessage.empty()) {
        return "Error has occurred, try again";
    }
    return rawMessage;
}

namespace {

std::string stripUnsafeText(const std::string& input, bool allowNewlines, size_t maxLen) {
    std::string out;
    out.reserve(std::min(input.size(), maxLen * 4));
    size_t charCount = 0;
    bool prevSpace = false;
    for (size_t i = 0; i < input.size() && charCount < maxLen; ++i) {
        unsigned char uc = static_cast<unsigned char>(input[i]);
        // Strip ASCII control chars, angle brackets (HTML/script guard), and null bytes
        if (uc == '\0' || uc == '<' || uc == '>') continue;
        if (uc < 0x20) {
            if (allowNewlines && uc == '\n') {
                out.push_back('\n');
                prevSpace = false;
                charCount++;
            } else if (uc == '\t' || uc == ' ') {
                if (!prevSpace && !out.empty()) {
                    out.push_back(' ');
                    prevSpace = true;
                    charCount++;
                }
            }
            continue;
        }
        if (uc == 0x7F) continue;
        if (uc == ' ') {
            if (!prevSpace && !out.empty()) {
                out.push_back(' ');
                prevSpace = true;
                charCount++;
            }
            continue;
        }
        prevSpace = false;
        out.push_back(static_cast<char>(uc));
        // Count UTF-8 leading bytes
        if ((uc & 0xC0) != 0x80) {
            charCount++;
        }
    }
    while (!out.empty() && (out.back() == ' ' || out.back() == '\n')) {
        out.pop_back();
    }
    return out;
}

bool isValidUsernameFormat(const std::string& username) {
    if (username.size() < 4 || username.size() > 30) return false;
    unsigned char first = static_cast<unsigned char>(username[0]);
    if (!std::isalpha(first)) return false;
    for (unsigned char c : username) {
        if (!std::isalnum(c) && c != '_') return false;
    }
    return true;
}

bool isValidIsoCountry(const std::string& iso2) {
    if (iso2.size() != 2) return false;
    for (const auto& entry : getAllCountries()) {
        if (entry.iso2 == iso2) return true;
    }
    return false;
}

bool isValidDobString(const std::string& dob, int currentYear) {
    if (dob.empty()) return true; // Optional until set
    if (dob.size() != 10 || dob[4] != '-' || dob[7] != '-') return false;
    for (size_t i = 0; i < 10; ++i) {
        if (i == 4 || i == 7) continue;
        if (!std::isdigit(static_cast<unsigned char>(dob[i]))) return false;
    }
    int year = std::atoi(dob.substr(0, 4).c_str());
    int month = std::atoi(dob.substr(5, 2).c_str());
    int day = std::atoi(dob.substr(8, 2).c_str());
    if (year < 1900 || year > currentYear - 13) return false;
    if (month < 1 || month > 12) return false;
    static constexpr int daysInMonth[12] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    int maxDay = daysInMonth[month - 1];
    bool leap = (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0));
    if (month == 2 && leap) maxDay = 29;
    return day >= 1 && day <= maxDay;
}

std::string normalizeGenderValue(const std::string& raw) {
    std::string low = toLowerAscii(raw);
    if (low == "male" || low == "female" || low == "non_binary" || low == "other" || low == "prefer_not_to_say") {
        return low;
    }
    return "prefer_not_to_say";
}

} // namespace

std::string deriveDefaultDisplayName(
    const std::string& email,
    const std::string& rawName
) {
    std::string cleanName = stripUnsafeText(rawName, false, 40);
    if (!cleanName.empty()) {
        return cleanName;
    }
    if (!email.empty()) {
        size_t atPos = email.find('@');
        std::string prefix = (atPos != std::string::npos) ? email.substr(0, atPos) : email;
        std::string sanitizedPrefix = stripUnsafeText(prefix, false, 30);
        if (!sanitizedPrefix.empty()) {
            return sanitizedPrefix;
        }
    }
    return "telefamuser";
}

std::string formatRandomTeleUsername(uint64_t randomBits) {
    uint64_t num = 10000000ULL + (randomBits % 90000000ULL);
    return "tele" + std::to_string(num);
}

std::string sanitizeBioText(const std::string& rawBio) {
    return stripUnsafeText(rawBio, true, 160);
}

ProfileValidationResult validateAndSanitizeProfile(
    const std::string& displayName,
    const std::string& username,
    const std::string& countryIso,
    const std::string& gender,
    const std::string& dateOfBirth,
    const std::string& bio,
    int currentYear
) {
    std::string cleanName = stripUnsafeText(displayName, false, 40);
    if (cleanName.empty()) {
        cleanName = "telefamuser";
    }

    std::string cleanHandle = toLowerAscii(stripUnsafeText(username, false, 32));
    if (!cleanHandle.empty() && cleanHandle[0] == '@') {
        cleanHandle = cleanHandle.substr(1);
    }
    if (!isValidUsernameFormat(cleanHandle)) {
        return {false, cleanName, cleanHandle, "", "", "", "", "INVALID_USERNAME"};
    }

    std::string cleanCountry = toUpperAscii(countryIso);
    if (!cleanCountry.empty() && !isValidIsoCountry(cleanCountry)) {
        return {false, cleanName, cleanHandle, cleanCountry, "", "", "", "INVALID_COUNTRY"};
    }

    std::string cleanGender = normalizeGenderValue(gender);
    std::string cleanDob = stripUnsafeText(dateOfBirth, false, 10);
    if (!isValidDobString(cleanDob, currentYear)) {
        return {false, cleanName, cleanHandle, cleanCountry, cleanGender, cleanDob, "", "INVALID_DOB"};
    }

    std::string cleanBio = stripUnsafeText(bio, true, 160);
    return {true, cleanName, cleanHandle, cleanCountry, cleanGender, cleanDob, cleanBio, ""};
}

std::string sha256HexBytes(const uint8_t* data, size_t len) {
    Sha256 ctx;
    if (data != nullptr && len > 0) {
        ctx.update(data, len);
    }
    auto d = ctx.digest();
    return bytesToHex(d.data(), d.size());
}

MediaInspectionResult inspectMediaPayload(
    const uint8_t* data,
    size_t len,
    const std::string& declaredExtension,
    int64_t maxBytes
) {
    if (data == nullptr || len < 12) {
        return {false, "", "", "", "EMPTY_OR_CORRUPT_MEDIA"};
    }
    if (static_cast<int64_t>(len) > maxBytes) {
        return {false, "", "", "", "FILE_TOO_LARGE"};
    }

    // Reject script / XML / SVG / HTML payloads explicitly
    std::string head(reinterpret_cast<const char*>(data), std::min<size_t>(len, 128));
    std::string lowHead = toLowerAscii(head);
    if (lowHead.find("<svg") != std::string::npos ||
        lowHead.find("<?xml") != std::string::npos ||
        lowHead.find("<html") != std::string::npos ||
        lowHead.find("<!doctype") != std::string::npos ||
        lowHead.find("<script") != std::string::npos) {
        return {false, "", "", "", "MALICIOUS_PAYLOAD"};
    }

    std::string mime;
    std::string ext;
    if (data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF) {
        mime = "image/jpeg";
        ext = "jpg";
    } else if (data[0] == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47 &&
               data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
        mime = "image/png";
        ext = "png";
    } else if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F' &&
               data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
        mime = "image/webp";
        ext = "webp";
    } else {
        return {false, "", "", "", "UNSUPPORTED_MEDIA_SIGNATURE"};
    }

    std::string decLow = toLowerAscii(declaredExtension);
    if (!decLow.empty()) {
        if (decLow[0] == '.') decLow = decLow.substr(1);
        bool extMatches = (ext == "jpg" && (decLow == "jpg" || decLow == "jpeg")) ||
                          (ext == "png" && decLow == "png") ||
                          (ext == "webp" && decLow == "webp");
        if (!extMatches) {
            return {false, mime, ext, "", "EXTENSION_MISMATCH"};
        }
    }

    std::string fp = sha256HexBytes(data, len);
    return {true, mime, ext, fp, ""};
}

std::string sanitizeCommunitySearchQuery(const std::string& rawQuery) {
    std::string cleaned = stripUnsafeText(rawQuery, false, 48);
    std::string out;
    out.reserve(cleaned.size());
    for (unsigned char c : cleaned) {
        if (c == ';' || c == '\'' || c == '\"' || c == '\\' || c == '`') continue;
        out.push_back(static_cast<char>(c));
    }
    return out;
}

std::string resolveFollowRelationshipState(bool iFollowThem, bool theyFollowMe) {
    if (iFollowThem && theyFollowMe) return "FRIENDS";
    if (iFollowThem) return "FOLLOWING";
    if (theyFollowMe) return "FOLLOW_BACK";
    return "NONE";
}

FollowRiskEvaluation evaluateClientFollowBurst(int tapsInLastMinute, int64_t msSinceLastTap) {
    int risk = 0;
    if (msSinceLastTap >= 0 && msSinceLastTap < 450) {
        risk += 40;
    } else if (msSinceLastTap >= 0 && msSinceLastTap < 900) {
        risk += 20;
    }
    if (tapsInLastMinute >= 12) {
        risk += 60;
    } else if (tapsInLastMinute >= 8) {
        risk += 35;
    }
    if (risk >= 70 || tapsInLastMinute >= 12) {
        return {false, std::min(100, risk), "rate_limit_or_risk_blocked"};
    }
    return {true, std::min(100, risk), ""};
}

std::string sanitizeNickname(const std::string& rawNickname) {
    return stripUnsafeText(rawNickname, false, 40);
}

std::string buildPublicProfileLink(const std::string& username) {
    std::string cleaned = toLowerAscii(stripUnsafeText(username, false, 32));
    if (!cleaned.empty() && cleaned[0] == '@') {
        cleaned = cleaned.substr(1);
    }
    if (!isValidUsernameFormat(cleaned)) {
        return "";
    }
    return "https://telefam.dev/@" + cleaned;
}

std::string parseProfileDeepLinkHandle(const std::string& rawUri) {
    if (rawUri.empty() || rawUri.size() > 512) {
        return "";
    }
    std::string trimmed = stripUnsafeText(rawUri, false, 512);
    if (trimmed.empty()) return "";

    std::string lower = toLowerAscii(trimmed);
    // Explicitly block dangerous URI schemes
    if (lower.rfind("javascript:", 0) == 0 ||
        lower.rfind("data:", 0) == 0 ||
        lower.rfind("file:", 0) == 0) {
        return "";
    }

    std::string candidate;
    if (lower.rfind("telefam://profile/", 0) == 0) {
        candidate = trimmed.substr(std::strlen("telefam://profile/"));
    } else if (lower.rfind("telefam://user/", 0) == 0) {
        candidate = trimmed.substr(std::strlen("telefam://user/"));
    } else if (lower.rfind("telefam://@", 0) == 0) {
        candidate = trimmed.substr(std::strlen("telefam://@"));
    } else {
        size_t schemePos = lower.find("://");
        if (schemePos != std::string::npos) {
            std::string scheme = lower.substr(0, schemePos);
            if (scheme != "https" && scheme != "http") {
                return "";
            }
            size_t hostStart = schemePos + 3;
            size_t pathStart = lower.find('/', hostStart);
            if (pathStart == std::string::npos) {
                return "";
            }
            std::string host = lower.substr(hostStart, pathStart - hostStart);
            // Strip optional port
            size_t colonPos = host.find(':');
            if (colonPos != std::string::npos) {
                host = host.substr(0, colonPos);
            }
            if (host != "telefam.dev" && host != "www.telefam.dev") {
                return "";
            }
            std::string path = trimmed.substr(pathStart);
            if (path.rfind("/@", 0) == 0) {
                candidate = path.substr(2);
            } else if (path.rfind("/u/", 0) == 0) {
                candidate = path.substr(3);
            } else if (path.rfind("/profile/", 0) == 0) {
                candidate = path.substr(9);
            } else {
                return "";
            }
        } else if (trimmed[0] == '@') {
            candidate = trimmed.substr(1);
        } else {
            return "";
        }
    }

    // Strip query parameters, fragments, or trailing slashes
    size_t cutPos = candidate.find_first_of("?#/");
    if (cutPos != std::string::npos) {
        candidate = candidate.substr(0, cutPos);
    }
    if (!candidate.empty() && candidate[0] == '@') {
        candidate = candidate.substr(1);
    }
    candidate = toLowerAscii(candidate);
    if (candidate.size() < 4 || candidate.size() > 64) {
        return "";
    }
    for (unsigned char ch : candidate) {
        if (!std::isalnum(ch) && ch != '_' && ch != '-') {
            return "";
        }
    }
    return candidate;
}

ReportValidationResult validateAndSanitizeReport(
    const std::string& category,
    const std::string& details
) {
    std::string cat = toLowerAscii(stripUnsafeText(category, false, 32));
    bool validCat = (cat == "spam" ||
                     cat == "harassment" ||
                     cat == "impersonation" ||
                     cat == "inappropriate" ||
                     cat == "scam" ||
                     cat == "other");
    if (!validCat) {
        return {false, "", "", "INVALID_REPORT_CATEGORY"};
    }
    std::string cleanDetails = stripUnsafeText(details, true, 400);
    return {true, cat, cleanDetails, ""};
}

namespace {

// GF(256) with primitive polynomial 0x11D for QR Reed-Solomon ECC
uint8_t gfMul(uint8_t x, uint8_t y) {
    uint16_t r = 0;
    for (int i = 7; i >= 0; --i) {
        r = (r << 1) ^ ((r >> 7) * 0x11D);
        if ((y >> i) & 1U) r ^= x;
    }
    return static_cast<uint8_t>(r & 0xFFU);
}

std::vector<uint8_t> rsGeneratorPoly(int degree) {
    std::vector<uint8_t> gen(static_cast<size_t>(degree), 0);
    gen[static_cast<size_t>(degree - 1)] = 1;
    uint8_t root = 1;
    for (int i = 0; i < degree; ++i) {
        for (int j = 0; j < degree; ++j) {
            gen[static_cast<size_t>(j)] = gfMul(gen[static_cast<size_t>(j)], root);
            if (j + 1 < degree) {
                gen[static_cast<size_t>(j)] ^= gen[static_cast<size_t>(j + 1)];
            }
        }
        root = gfMul(root, 0x02);
    }
    return gen;
}

std::vector<uint8_t> rsComputeRemainder(const std::vector<uint8_t>& data, const std::vector<uint8_t>& gen) {
    int degree = static_cast<int>(gen.size());
    std::vector<uint8_t> rem(static_cast<size_t>(degree), 0);
    for (uint8_t b : data) {
        uint8_t factor = static_cast<uint8_t>(b ^ rem[0]);
        for (int i = 0; i < degree - 1; ++i) {
            rem[static_cast<size_t>(i)] = rem[static_cast<size_t>(i + 1)];
        }
        rem[static_cast<size_t>(degree - 1)] = 0;
        for (int i = 0; i < degree; ++i) {
            rem[static_cast<size_t>(i)] ^= gfMul(gen[static_cast<size_t>(i)], factor);
        }
    }
    return rem;
}

struct QrVersionSpecH {
    int version;
    int totalCodewords;
    int ecPerBlock;
    int group1Blocks;
    int group1Data;
    int group2Blocks;
    int group2Data;
    int maxByteCapacity;
};

// Exact ISO/IEC 18004 Versions 1..8 Error Correction Level H parameters
static constexpr QrVersionSpecH kQrSpecsH[] = {
    {1,  26, 17, 1,  9, 0,  0,  7},
    {2,  44, 28, 1, 16, 0,  0, 14},
    {3,  70, 22, 2, 13, 0,  0, 24},
    {4, 100, 16, 4,  9, 0,  0, 34},
    {5, 134, 22, 2, 11, 2, 12, 44},
    {6, 172, 28, 4, 15, 0,  0, 58},
    {7, 196, 26, 4, 13, 1, 14, 64},
    {8, 242, 26, 4, 14, 2, 15, 84}
};

std::vector<int> getAlignmentPositions(int version) {
    if (version == 1) return {};
    int size = version * 4 + 17;
    int numAlign = version / 7 + 2;
    int step = (version == 32) ? 26 : ((version * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2);
    std::vector<int> result;
    result.push_back(6);
    for (int i = 0, pos = size - 7; i < numAlign - 1; ++i, pos -= step) {
        result.insert(result.begin() + 1, pos);
    }
    return result;
}

void setFinderPattern(std::vector<int8_t>& grid, std::vector<uint8_t>& isFn, int sz, int row, int col) {
    for (int dy = -1; dy <= 7; ++dy) {
        for (int dx = -1; dx <= 7; ++dx) {
            int r = row + dy;
            int c = col + dx;
            if (r < 0 || r >= sz || c < 0 || c >= sz) continue;
            bool dark = (dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6) &&
                        (dx == 0 || dx == 6 || dy == 0 || dy == 6 ||
                         (dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4));
            size_t idx = static_cast<size_t>(r * sz + c);
            grid[idx] = dark ? 1 : 0;
            isFn[idx] = 1;
        }
    }
}

void setAlignmentPattern(std::vector<int8_t>& grid, std::vector<uint8_t>& isFn, int sz, int row, int col) {
    for (int dy = -2; dy <= 2; ++dy) {
        for (int dx = -2; dx <= 2; ++dx) {
            int r = row + dy;
            int c = col + dx;
            bool dark = (std::abs(dx) == 2 || std::abs(dy) == 2 || (dx == 0 && dy == 0));
            size_t idx = static_cast<size_t>(r * sz + c);
            grid[idx] = dark ? 1 : 0;
            isFn[idx] = 1;
        }
    }
}

void writeFormatBitsH(std::vector<int8_t>& grid, std::vector<uint8_t>& isFn, int sz, int maskIdx) {
    // Error correction Level H indicator bits = 2 (binary 10)
    int data = (2 << 3) | maskIdx;
    int rem = data;
    for (int i = 0; i < 10; ++i) {
        rem = (rem << 1) ^ (((rem >> 9) & 1) * 0x537);
    }
    int bits = ((data << 10) | rem) ^ 0x5412;

    for (int i = 0; i <= 5; ++i) {
        int8_t bit = static_cast<int8_t>((bits >> i) & 1);
        grid[static_cast<size_t>(8 * sz + i)] = bit;
        isFn[static_cast<size_t>(8 * sz + i)] = 1;
    }
    grid[static_cast<size_t>(8 * sz + 7)] = static_cast<int8_t>((bits >> 6) & 1);
    isFn[static_cast<size_t>(8 * sz + 7)] = 1;
    grid[static_cast<size_t>(8 * sz + 8)] = static_cast<int8_t>((bits >> 7) & 1);
    isFn[static_cast<size_t>(8 * sz + 8)] = 1;
    grid[static_cast<size_t>(7 * sz + 8)] = static_cast<int8_t>((bits >> 8) & 1);
    isFn[static_cast<size_t>(7 * sz + 8)] = 1;
    for (int i = 9; i < 15; ++i) {
        int r = 14 - i;
        grid[static_cast<size_t>(r * sz + 8)] = static_cast<int8_t>((bits >> i) & 1);
        isFn[static_cast<size_t>(r * sz + 8)] = 1;
    }

    for (int i = 0; i < 8; ++i) {
        int c = sz - 1 - i;
        grid[static_cast<size_t>(8 * sz + c)] = static_cast<int8_t>((bits >> i) & 1);
        isFn[static_cast<size_t>(8 * sz + c)] = 1;
    }
    for (int i = 8; i < 15; ++i) {
        int r = sz - 15 + i;
        grid[static_cast<size_t>(r * sz + 8)] = static_cast<int8_t>((bits >> i) & 1);
        isFn[static_cast<size_t>(r * sz + 8)] = 1;
    }
    grid[static_cast<size_t>((sz - 8) * sz + 8)] = 1; // Dark module
    isFn[static_cast<size_t>((sz - 8) * sz + 8)] = 1;
}

void writeVersionBits(std::vector<int8_t>& grid, std::vector<uint8_t>& isFn, int sz, int version) {
    if (version < 7) return;
    int rem = version;
    for (int i = 0; i < 12; ++i) {
        rem = (rem << 1) ^ (((rem >> 11) & 1) * 0x1F25);
    }
    int bits = (version << 12) | rem;
    for (int i = 0; i < 18; ++i) {
        int8_t bit = static_cast<int8_t>((bits >> i) & 1);
        int a = sz - 11 + (i % 3);
        int b = i / 3;
        grid[static_cast<size_t>(a * sz + b)] = bit;
        isFn[static_cast<size_t>(a * sz + b)] = 1;
        grid[static_cast<size_t>(b * sz + a)] = bit;
        isFn[static_cast<size_t>(b * sz + a)] = 1;
    }
}

bool maskPredicate(int maskIdx, int r, int c) {
    switch (maskIdx) {
        case 0: return ((r + c) % 2) == 0;
        case 1: return (r % 2) == 0;
        case 2: return (c % 3) == 0;
        case 3: return ((r + c) % 3) == 0;
        case 4: return ((r / 2 + c / 3) % 2) == 0;
        case 5: return (((r * c) % 2) + ((r * c) % 3)) == 0;
        case 6: return ((((r * c) % 2) + ((r * c) % 3)) % 2) == 0;
        case 7: return ((((r + c) % 2) + ((r * c) % 3)) % 2) == 0;
        default: return false;
    }
}

int computePenaltyScore(const std::vector<int8_t>& grid, int sz) {
    int penalty = 0;
    // Rule 1: Runs of >= 5 same-color modules in rows/columns
    for (int r = 0; r < sz; ++r) {
        int runColor = grid[static_cast<size_t>(r * sz)];
        int runLen = 1;
        for (int c = 1; c < sz; ++c) {
            int val = grid[static_cast<size_t>(r * sz + c)];
            if (val == runColor) {
                runLen++;
                if (runLen == 5) penalty += 3;
                else if (runLen > 5) penalty += 1;
            } else {
                runColor = val;
                runLen = 1;
            }
        }
    }
    for (int c = 0; c < sz; ++c) {
        int runColor = grid[static_cast<size_t>(c)];
        int runLen = 1;
        for (int r = 1; r < sz; ++r) {
            int val = grid[static_cast<size_t>(r * sz + c)];
            if (val == runColor) {
                runLen++;
                if (runLen == 5) penalty += 3;
                else if (runLen > 5) penalty += 1;
            } else {
                runColor = val;
                runLen = 1;
            }
        }
    }
    // Rule 2: 2x2 blocks
    for (int r = 0; r < sz - 1; ++r) {
        for (int c = 0; c < sz - 1; ++c) {
            int v = grid[static_cast<size_t>(r * sz + c)];
            if (v == grid[static_cast<size_t>(r * sz + c + 1)] &&
                v == grid[static_cast<size_t>((r + 1) * sz + c)] &&
                v == grid[static_cast<size_t>((r + 1) * sz + c + 1)]) {
                penalty += 3;
            }
        }
    }
    // Rule 3: Finder-like 1:1:3:1:1 patterns
    auto checkRun = [&](int idx, int stride, int limit) -> int {
        int hits = 0;
        for (int i = 0; i <= limit - 11; ++i) {
            auto at = [&](int k) -> int { return grid[static_cast<size_t>(idx + (i + k) * stride)]; };
            bool p1 = at(0)==1 && at(1)==0 && at(2)==1 && at(3)==1 && at(4)==1 && at(5)==0 && at(6)==1 && at(7)==0 && at(8)==0 && at(9)==0 && at(10)==0;
            bool p2 = at(0)==0 && at(1)==0 && at(2)==0 && at(3)==0 && at(4)==1 && at(5)==0 && at(6)==1 && at(7)==1 && at(8)==1 && at(9)==0 && at(10)==1;
            if (p1 || p2) hits += 40;
        }
        return hits;
    };
    for (int r = 0; r < sz; ++r) penalty += checkRun(r * sz, 1, sz);
    for (int c = 0; c < sz; ++c) penalty += checkRun(c, sz, sz);
    // Rule 4: Dark ratio deviation
    int dark = 0;
    for (int8_t v : grid) if (v == 1) dark++;
    int total = sz * sz;
    int pct = (dark * 100) / total;
    int prev5 = (pct / 5) * 5;
    int next5 = prev5 + 5;
    int d1 = std::abs(prev5 - 50) / 5;
    int d2 = std::abs(next5 - 50) / 5;
    penalty += std::min(d1, d2) * 10;
    return penalty;
}

} // namespace

QrMatrixResult generateQrCodeMatrix(const std::string& content) {
    if (content.empty()) {
        return {false, 0, "", "EMPTY_QR_CONTENT"};
    }
    const int byteLen = static_cast<int>(content.size());
    const QrVersionSpecH* chosen = nullptr;
    for (const auto& spec : kQrSpecsH) {
        if (byteLen <= spec.maxByteCapacity) {
            chosen = &spec;
            break;
        }
    }
    if (chosen == nullptr) {
        return {false, 0, "", "QR_CONTENT_TOO_LONG"};
    }

    // Build bit stream: Mode 0100 (Byte), 8-bit count, bytes, terminator, byte padding, 0xEC/0x11
    const int totalDataCodewords = chosen->group1Blocks * chosen->group1Data + chosen->group2Blocks * chosen->group2Data;
    std::vector<uint8_t> bits;
    bits.reserve(static_cast<size_t>(totalDataCodewords * 8));
    auto pushBits = [&](uint32_t val, int count) {
        for (int i = count - 1; i >= 0; --i) {
            bits.push_back(static_cast<uint8_t>((val >> i) & 1U));
        }
    };
    pushBits(0b0100U, 4);
    pushBits(static_cast<uint32_t>(byteLen), 8);
    for (unsigned char ch : content) {
        pushBits(static_cast<uint32_t>(ch), 8);
    }
    const int capBits = totalDataCodewords * 8;
    int termBits = std::min(4, capBits - static_cast<int>(bits.size()));
    pushBits(0, termBits);
    while ((bits.size() % 8) != 0) {
        bits.push_back(0);
    }
    std::vector<uint8_t> dataCw;
    dataCw.reserve(static_cast<size_t>(totalDataCodewords));
    for (size_t i = 0; i < bits.size(); i += 8) {
        uint8_t b = 0;
        for (int j = 0; j < 8; ++j) {
            b = static_cast<uint8_t>((b << 1) | bits[i + static_cast<size_t>(j)]);
        }
        dataCw.push_back(b);
    }
    static constexpr uint8_t padBytes[2] = {0xEC, 0x11};
    int padIdx = 0;
    while (static_cast<int>(dataCw.size()) < totalDataCodewords) {
        dataCw.push_back(padBytes[padIdx & 1]);
        padIdx++;
    }

    // Split into blocks & compute Reed-Solomon ECC
    std::vector<std::vector<uint8_t>> dataBlocks;
    std::vector<std::vector<uint8_t>> ecBlocks;
    std::vector<uint8_t> gen = rsGeneratorPoly(chosen->ecPerBlock);
    size_t offset = 0;
    int totalBlocks = chosen->group1Blocks + chosen->group2Blocks;
    for (int b = 0; b < totalBlocks; ++b) {
        int blockDataLen = (b < chosen->group1Blocks) ? chosen->group1Data : chosen->group2Data;
        std::vector<uint8_t> blk(dataCw.begin() + static_cast<ptrdiff_t>(offset),
                                 dataCw.begin() + static_cast<ptrdiff_t>(offset + static_cast<size_t>(blockDataLen)));
        offset += static_cast<size_t>(blockDataLen);
        std::vector<uint8_t> ec = rsComputeRemainder(blk, gen);
        dataBlocks.push_back(std::move(blk));
        ecBlocks.push_back(std::move(ec));
    }

    // Interleave data codewords + EC codewords
    std::vector<uint8_t> finalCw;
    finalCw.reserve(static_cast<size_t>(chosen->totalCodewords));
    int maxDataCols = std::max(chosen->group1Data, chosen->group2Data);
    for (int col = 0; col < maxDataCols; ++col) {
        for (int b = 0; b < totalBlocks; ++b) {
            if (col < static_cast<int>(dataBlocks[static_cast<size_t>(b)].size())) {
                finalCw.push_back(dataBlocks[static_cast<size_t>(b)][static_cast<size_t>(col)]);
            }
        }
    }
    for (int col = 0; col < chosen->ecPerBlock; ++col) {
        for (int b = 0; b < totalBlocks; ++b) {
            finalCw.push_back(ecBlocks[static_cast<size_t>(b)][static_cast<size_t>(col)]);
        }
    }

    // Setup matrix
    const int sz = chosen->version * 4 + 17;
    std::vector<int8_t> baseGrid(static_cast<size_t>(sz * sz), 0);
    std::vector<uint8_t> isFn(static_cast<size_t>(sz * sz), 0);

    setFinderPattern(baseGrid, isFn, sz, 0, 0);
    setFinderPattern(baseGrid, isFn, sz, 0, sz - 7);
    setFinderPattern(baseGrid, isFn, sz, sz - 7, 0);

    // Timing patterns
    for (int i = 8; i < sz - 8; ++i) {
        int8_t bit = (i % 2 == 0) ? 1 : 0;
        if (!isFn[static_cast<size_t>(6 * sz + i)]) {
            baseGrid[static_cast<size_t>(6 * sz + i)] = bit;
            isFn[static_cast<size_t>(6 * sz + i)] = 1;
        }
        if (!isFn[static_cast<size_t>(i * sz + 6)]) {
            baseGrid[static_cast<size_t>(i * sz + 6)] = bit;
            isFn[static_cast<size_t>(i * sz + 6)] = 1;
        }
    }

    // Alignment patterns
    auto alignPos = getAlignmentPositions(chosen->version);
    for (size_t i = 0; i < alignPos.size(); ++i) {
        for (size_t j = 0; j < alignPos.size(); ++j) {
            bool skipCorner = (i == 0 && j == 0) ||
                              (i == 0 && j == alignPos.size() - 1) ||
                              (i == alignPos.size() - 1 && j == 0);
            if (!skipCorner) {
                setAlignmentPattern(baseGrid, isFn, sz, alignPos[i], alignPos[j]);
            }
        }
    }

    // Reserve format + version function areas before placing data bits
    writeFormatBitsH(baseGrid, isFn, sz, 0);
    writeVersionBits(baseGrid, isFn, sz, chosen->version);

    // Place data/EC bits in zigzag columns
    size_t bitIndex = 0;
    const size_t totalDataBits = finalCw.size() * 8;
    for (int right = sz - 1; right >= 1; right -= 2) {
        if (right == 6) right = 5;
        bool upward = (((sz - 1 - right) / 2) % 2) == 0;
        for (int step = 0; step < sz; ++step) {
            int r = upward ? (sz - 1 - step) : step;
            for (int dx = 0; dx < 2; ++dx) {
                int c = right - dx;
                size_t idx = static_cast<size_t>(r * sz + c);
                if (!isFn[idx]) {
                    int8_t bit = 0;
                    if (bitIndex < totalDataBits) {
                        uint8_t cwByte = finalCw[bitIndex / 8];
                        int shift = 7 - static_cast<int>(bitIndex % 8);
                        bit = static_cast<int8_t>((cwByte >> shift) & 1U);
                        bitIndex++;
                    }
                    baseGrid[idx] = bit;
                }
            }
        }
    }

    // Evaluate all 8 masks and keep lowest penalty
    int bestMask = 0;
    int bestPenalty = 0x7FFFFFFF;
    std::vector<int8_t> bestGrid;
    for (int m = 0; m < 8; ++m) {
        std::vector<int8_t> cand = baseGrid;
        std::vector<uint8_t> fnCopy = isFn;
        for (int r = 0; r < sz; ++r) {
            for (int c = 0; c < sz; ++c) {
                size_t idx = static_cast<size_t>(r * sz + c);
                if (!fnCopy[idx] && maskPredicate(m, r, c)) {
                    cand[idx] ^= 1;
                }
            }
        }
        writeFormatBitsH(cand, fnCopy, sz, m);
        int pen = computePenaltyScore(cand, sz);
        if (pen < bestPenalty) {
            bestPenalty = pen;
            bestMask = m;
            bestGrid = std::move(cand);
        }
    }
    (void)bestMask;

    std::string outBits;
    outBits.reserve(bestGrid.size());
    for (int8_t v : bestGrid) {
        outBits.push_back(v ? '1' : '0');
    }
    return {true, sz, outBits, ""};
}

std::string normalizePrivacyScope3(const std::string& raw, const std::string& fallback) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 24));
    if (low == "anyone" || low == "friends" || low == "nobody") {
        return low;
    }
    return fallback;
}

std::string normalizeScreenshotScope(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 24));
    if (low == "nobody") return "nobody";
    return "anyone";
}

std::string normalizeVideoQuality(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 24));
    if (low == "high" || low == "data_saver" || low == "auto") {
        return low;
    }
    return "auto";
}

std::string normalizeLanguageCode(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 8));
    static const char* allowed[] = {"en", "sw", "fr", "es", "ar", "hi", "pt", "zh", "ja", "ko", "de"};
    for (const char* code : allowed) {
        if (low == code) return low;
    }
    return "en";
}

std::string validateQrHexColor(const std::string& rawHex, const std::string& fallbackHex) {
    std::string clean = toUpperAscii(stripUnsafeText(rawHex, false, 12));
    if (clean.size() != 7 || clean[0] != '#') return fallbackHex;
    for (size_t i = 1; i < 7; ++i) {
        if (!std::isxdigit(static_cast<unsigned char>(clean[i]))) return fallbackHex;
    }
    return clean;
}

std::string sanitizeDeletionReason(const std::string& reasonCode, const std::string& customNote) {
    std::string code = toLowerAscii(stripUnsafeText(reasonCode, false, 40));
    bool validCode = (code == "taking_a_break" ||
                      code == "privacy_concerns" ||
                      code == "too_many_notifications" ||
                      code == "created_another_account" ||
                      code == "technical_issues" ||
                      code == "other");
    if (!validCode) code = "other";
    std::string cleanNote = stripUnsafeText(customNote, true, 240);
    if (cleanNote.empty()) return code;
    return code + ": " + cleanNote;
}

TicketValidationResult validateAndSanitizeTicket(
    const std::string& kind,
    const std::string& category,
    const std::string& subject,
    const std::string& details
) {
    std::string k = toLowerAscii(stripUnsafeText(kind, false, 16));
    if (k != "help" && k != "problem") {
        return {false, "", "", "", "", "INVALID_TICKET_KIND"};
    }
    std::string cat = toLowerAscii(stripUnsafeText(category, false, 32));
    bool validCat = (cat == "bug" || cat == "account" || cat == "privacy" ||
                     cat == "safety" || cat == "performance" || cat == "feedback" || cat == "other");
    if (!validCat) {
        return {false, k, "", "", "", "INVALID_TICKET_CATEGORY"};
    }
    std::string cleanSubj = stripUnsafeText(subject, false, 100);
    if (cleanSubj.size() < 3) {
        return {false, k, cat, cleanSubj, "", "SUBJECT_TOO_SHORT"};
    }
    std::string cleanDet = stripUnsafeText(details, true, 800);
    if (cleanDet.size() < 10) {
        return {false, k, cat, cleanSubj, cleanDet, "DETAILS_TOO_SHORT"};
    }
    return {true, k, cat, cleanSubj, cleanDet, ""};
}

namespace {

std::string u64ToHex(uint64_t val) {
    static const char* kHex = "0123456789abcdef";
    std::string out(16, '0');
    for (int i = 15; i >= 0; --i) {
        out[static_cast<size_t>(i)] = kHex[val & 0xFU];
        val >>= 4;
    }
    return out;
}

bool hexToU64(const std::string& hex, uint64_t& out) {
    if (hex.size() != 16) return false;
    uint64_t v = 0;
    for (char c : hex) {
        v <<= 4;
        if (c >= '0' && c <= '9') v |= static_cast<uint64_t>(c - '0');
        else if (c >= 'a' && c <= 'f') v |= static_cast<uint64_t>(10 + (c - 'a'));
        else if (c >= 'A' && c <= 'F') v |= static_cast<uint64_t>(10 + (c - 'A'));
        else return false;
    }
    out = v;
    return true;
}

size_t utf8CodePointCount(const std::string& s) {
    size_t count = 0;
    for (unsigned char c : s) {
        if ((c & 0xC0U) != 0x80U) ++count;
    }
    return count;
}

bool extInList(const std::string& ext, const std::vector<std::string>& allowed) {
    if (ext.empty()) return true;
    for (const auto& item : allowed) {
        if (ext == item) return true;
    }
    return false;
}

bool isLikelySrtOrVtt(const uint8_t* data, size_t len, bool& isVtt) {
    if (!data || len < 6 || len > 2097152) return false;
    size_t scanLen = std::min<size_t>(len, 4096);
    std::string head(reinterpret_cast<const char*>(data), scanLen);
    // Reject HTML/script injections in subtitle files
    std::string lowerHead = toLowerAscii(head);
    if (lowerHead.find("<script") != std::string::npos ||
        lowerHead.find("<?php") != std::string::npos ||
        lowerHead.find("javascript:") != std::string::npos) {
        return false;
    }
    if (head.rfind("WEBVTT", 0) == 0 ||
        (len >= 9 && data[0] == 0xEF && data[1] == 0xBB && data[2] == 0xBF &&
         head.find("WEBVTT") != std::string::npos)) {
        isVtt = true;
        return true;
    }
    if (head.find("-->") != std::string::npos) {
        isVtt = false;
        return true;
    }
    return false;
}

} // namespace

ExtendedMediaInspectionResult inspectAnyMediaPayload(
    const uint8_t* data,
    size_t len,
    const std::string& declaredExtension,
    int64_t maxBytes
) {
    if (data == nullptr || len < 6) {
        return {false, "", "", "", "", "EMPTY_OR_CORRUPT_MEDIA"};
    }
    if (maxBytes > 0 && static_cast<int64_t>(len) > maxBytes) {
        return {false, "", "", "", "", "FILE_TOO_LARGE"};
    }

    std::string ext = toLowerAscii(declaredExtension);
    if (!ext.empty() && ext[0] == '.') {
        ext = ext.substr(1);
    }

    std::string fp = sha256HexBytes(data, len);

    // 1. Images: JPEG, PNG, WEBP, GIF, HEIC/HEIF
    if (len >= 3 && data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF) {
        if (!extInList(ext, {"jpg", "jpeg"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "image", "image/jpeg", "jpg", fp, ""};
    }
    if (len >= 8 && data[0] == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47 &&
        data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
        if (!extInList(ext, {"png"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "image", "image/png", "png", fp, ""};
    }
    if (len >= 12 && std::memcmp(data, "RIFF", 4) == 0 && std::memcmp(data + 8, "WEBP", 4) == 0) {
        if (!extInList(ext, {"webp"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "image", "image/webp", "webp", fp, ""};
    }
    if (len >= 6 && (std::memcmp(data, "GIF87a", 6) == 0 || std::memcmp(data, "GIF89a", 6) == 0)) {
        if (!extInList(ext, {"gif"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "image", "image/gif", "gif", fp, ""};
    }

    // 2. ISO Base Media File Format (MP4, MOV, M4A, HEIC)
    if (len >= 12 && std::memcmp(data + 4, "ftyp", 4) == 0) {
        std::string brand(reinterpret_cast<const char*>(data + 8), 4);
        if (brand == "heic" || brand == "heix" || brand == "hevc" || brand == "mif1" || brand == "msf1") {
            if (!extInList(ext, {"heic", "heif"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
            return {true, "image", "image/heic", "heic", fp, ""};
        }
        if (brand == "M4A " || brand == "M4B ") {
            if (!extInList(ext, {"m4a", "mp4", "aac"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
            return {true, "audio", "audio/mp4", "m4a", fp, ""};
        }
        if (brand == "qt  ") {
            if (!extInList(ext, {"mov", "mp4"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
            return {true, "video", "video/quicktime", "mov", fp, ""};
        }
        if (!extInList(ext, {"mp4", "m4v", "mov"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "video", "video/mp4", "mp4", fp, ""};
    }

    // 3. EBML Container (MKV / WebM)
    if (len >= 4 && data[0] == 0x1A && data[1] == 0x45 && data[2] == 0xDF && data[3] == 0xA3) {
        if (ext == "mkv") return {true, "video", "video/x-matroska", "mkv", fp, ""};
        if (!extInList(ext, {"webm", "mkv"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "video", "video/webm", "webm", fp, ""};
    }

    // 4. AVI / WAV RIFF
    if (len >= 12 && std::memcmp(data, "RIFF", 4) == 0 && std::memcmp(data + 8, "AVI ", 4) == 0) {
        if (!extInList(ext, {"avi"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "video", "video/x-msvideo", "avi", fp, ""};
    }
    if (len >= 12 && std::memcmp(data, "RIFF", 4) == 0 && std::memcmp(data + 8, "WAVE", 4) == 0) {
        if (!extInList(ext, {"wav"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "audio", "audio/wav", "wav", fp, ""};
    }

    // 5. Audio Streams: MP3 (ID3 / frame sync), OGG/Opus, FLAC, ADTS AAC
    if (len >= 3 && std::memcmp(data, "ID3", 3) == 0) {
        if (!extInList(ext, {"mp3"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "audio", "audio/mpeg", "mp3", fp, ""};
    }
    if (len >= 2 && data[0] == 0xFF && (data[1] & 0xF6U) == 0xF0U) {
        if (!extInList(ext, {"aac", "mp3"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "audio", "audio/aac", "aac", fp, ""};
    }
    if (len >= 4 && std::memcmp(data, "OggS", 4) == 0) {
        if (!extInList(ext, {"ogg", "opus"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "audio", "audio/ogg", "ogg", fp, ""};
    }
    if (len >= 4 && std::memcmp(data, "fLaC", 4) == 0) {
        if (!extInList(ext, {"flac"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "audio", "audio/flac", "flac", fp, ""};
    }

    // 6. Subtitles: VTT / SRT
    bool isVtt = false;
    if (isLikelySrtOrVtt(data, len, isVtt)) {
        std::string canonical = isVtt ? "vtt" : "srt";
        if (!extInList(ext, {"srt", "vtt", "txt"})) return {false, "", "", "", "", "EXTENSION_MISMATCH"};
        return {true, "subtitle", isVtt ? "text/vtt" : "application/x-subrip", canonical, fp, ""};
    }

    return {false, "", "", "", "", "INVALID_MAGIC_BYTES"};
}

std::string computeDHash64Hex(const uint8_t* gray9x8) {
    if (!gray9x8) return "0000000000000000";
    uint64_t hash = 0;
    int bit = 0;
    for (int y = 0; y < 8; ++y) {
        const uint8_t* row = gray9x8 + (y * 9);
        for (int x = 0; x < 8; ++x) {
            if (row[x] > row[x + 1]) {
                hash |= (1ULL << bit);
            }
            ++bit;
        }
    }
    return u64ToHex(hash);
}

std::string computePHash64Hex(const uint8_t* gray32x32) {
    if (!gray32x32) return "0000000000000000";
    constexpr double kPi = 3.14159265358979323846;
    std::array<double, 64> lowFreq{};
    // Separable partial 2D DCT for top-left 8x8 block (excluding DC[0] when computing median)
    std::array<double, 8 * 32> rowDct{};
    for (int y = 0; y < 32; ++y) {
        for (int u = 0; u < 8; ++u) {
            double sum = 0.0;
            for (int x = 0; x < 32; ++x) {
                sum += static_cast<double>(gray32x32[y * 32 + x]) *
                       std::cos((2.0 * x + 1.0) * u * kPi / 64.0);
            }
            rowDct[static_cast<size_t>(y * 8 + u)] = sum;
        }
    }
    for (int v = 0; v < 8; ++v) {
        for (int u = 0; u < 8; ++u) {
            double sum = 0.0;
            for (int y = 0; y < 32; ++y) {
                sum += rowDct[static_cast<size_t>(y * 8 + u)] *
                       std::cos((2.0 * y + 1.0) * v * kPi / 64.0);
            }
            double cu = (u == 0) ? 0.70710678 : 1.0;
            double cv = (v == 0) ? 0.70710678 : 1.0;
            lowFreq[static_cast<size_t>(v * 8 + u)] = (sum * cu * cv) / 16.0;
        }
    }
    std::array<double, 63> acCoeffs{};
    for (int i = 1; i < 64; ++i) {
        acCoeffs[static_cast<size_t>(i - 1)] = lowFreq[static_cast<size_t>(i)];
    }
    std::array<double, 63> sorted = acCoeffs;
    std::sort(sorted.begin(), sorted.end());
    double median = sorted[31];
    uint64_t hash = 0;
    for (int i = 0; i < 64; ++i) {
        if (lowFreq[static_cast<size_t>(i)] > median) {
            hash |= (1ULL << i);
        }
    }
    return u64ToHex(hash);
}

std::string computeAudioFingerprint64Hex(const int16_t* pcmSamples, size_t sampleCount, int sampleRate) {
    if (!pcmSamples || sampleCount < 64) return "0000000000000000";
    (void)sampleRate;
    constexpr size_t kBands = 64;
    size_t step = sampleCount / kBands;
    if (step == 0) step = 1;
    std::array<double, kBands> bandFeatures{};
    for (size_t b = 0; b < kBands; ++b) {
        size_t start = b * step;
        size_t end = (b == kBands - 1) ? sampleCount : std::min(sampleCount, start + step);
        double energy = 0.0;
        double flux = 0.0;
        int16_t prev = pcmSamples[start];
        for (size_t i = start; i < end; ++i) {
            double s = static_cast<double>(pcmSamples[i]) / 32768.0;
            energy += s * s;
            flux += std::abs(static_cast<double>(pcmSamples[i] - prev)) / 32768.0;
            prev = pcmSamples[i];
        }
        size_t count = std::max<size_t>(1, end - start);
        double rms = std::sqrt(energy / static_cast<double>(count));
        double meanFlux = flux / static_cast<double>(count);
        bandFeatures[b] = rms * 0.65 + meanFlux * 0.35;
    }
    uint64_t hash = 0;
    for (size_t b = 0; b < kBands; ++b) {
        double nextVal = bandFeatures[(b + 1) % kBands];
        if (bandFeatures[b] > nextVal) {
            hash |= (1ULL << b);
        }
    }
    return u64ToHex(hash);
}

int hammingDistance64Hex(const std::string& hexA, const std::string& hexB) {
    uint64_t a = 0;
    uint64_t b = 0;
    if (!hexToU64(hexA, a) || !hexToU64(hexB, b)) return 64;
    uint64_t x = a ^ b;
    int dist = 0;
    while (x != 0) {
        x &= (x - 1ULL);
        ++dist;
    }
    return dist;
}

int backgroundMaxChars(const std::string& backgroundId) {
    std::string clean = toLowerAscii(stripUnsafeText(backgroundId, false, 32));
    if (clean.empty() || clean == "none") return 0;
    // Strict crisp readability limit for styled card backgrounds; silently reverts to plain text beyond this cap
    return 160;
}

bool shouldAutoRemoveBackground(const std::string& backgroundId, const std::string& text) {
    int cap = backgroundMaxChars(backgroundId);
    if (cap <= 0) return false;
    return static_cast<int>(utf8CodePointCount(text)) > cap;
}

std::string normalizePostAudience(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 24));
    if (low == "public" || low == "friends" || low == "subscribers" || low == "nobody") {
        return low;
    }
    return "public";
}

std::string normalizePostFontId(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 32));
    static const char* allowed[] = {
        "plus_jakarta", "poppins", "inter", "jetbrains_mono", "playfair",
        "montserrat", "space_grotesk", "pacifico", "lora", "oswald"
    };
    for (const char* id : allowed) {
        if (low == id) return low;
    }
    return "plus_jakarta";
}

std::string normalizePostBackgroundId(const std::string& raw) {
    std::string low = toLowerAscii(stripUnsafeText(raw, false, 32));
    static const char* allowed[] = {
        "none",
        "bg_sunset_peaks", "bg_violet_pulse", "bg_ocean_surge", "bg_obsidian_mesh",
        "bg_crimson_flare", "bg_emerald_mist", "bg_golden_hour", "bg_midnight_indigo",
        "bg_solid_charcoal", "bg_solid_crimson", "bg_solid_cobalt", "bg_solid_forest",
        "bg_solid_amber", "bg_solid_plum", "bg_aurora_wave"
    };
    for (const char* id : allowed) {
        if (low == id) return low;
    }
    return "none";
}

std::vector<std::string> extractSanitizedHashtags(const std::string& input) {
    std::vector<std::string> out;
    std::string clean = stripUnsafeText(input, true, 600);
    size_t i = 0;
    while (i < clean.size() && out.size() < 15) {
        if (clean[i] == '#' || (i == 0 && !std::isspace(static_cast<unsigned char>(clean[i])))) {
            if (clean[i] == '#') ++i;
            std::string tag;
            while (i < clean.size() && tag.size() < 32) {
                unsigned char ch = static_cast<unsigned char>(clean[i]);
                if (std::isalnum(ch) || ch == '_') {
                    tag.push_back(static_cast<char>(std::tolower(ch)));
                    ++i;
                } else {
                    break;
                }
            }
            if (tag.size() >= 2) {
                bool dup = false;
                for (const auto& existing : out) {
                    if (existing == tag) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) out.push_back(tag);
            }
        } else {
            ++i;
        }
    }
    return out;
}

PostValidationResult validateAndSanitizePost(
    const std::string& rawText,
    const std::string& rawDescription,
    const std::string& rawHashtags,
    const std::string& rawAudience,
    const std::string& rawFontId,
    int fontSizeSp,
    const std::string& rawBackgroundId,
    int photoCount,
    bool hasVideo,
    int64_t trimStartMs,
    int64_t trimEndMs
) {
    std::string text = stripUnsafeText(rawText, true, 4000);
    std::string desc = stripUnsafeText(rawDescription, true, 2200);
    std::string audience = normalizePostAudience(rawAudience);
    std::string fontId = normalizePostFontId(rawFontId);
    int clampedSize = std::max(13, std::min(34, fontSizeSp));
    std::string bgId = normalizePostBackgroundId(rawBackgroundId);
    bool autoRemoved = false;

    if (photoCount > 20 || photoCount < 0) {
        return {false, "", "", {}, audience, fontId, clampedSize, "none", false, "TOO_MANY_PHOTOS"};
    }
    if (photoCount > 0 && hasVideo) {
        return {false, "", "", {}, audience, fontId, clampedSize, "none", false, "MIXED_MEDIA_UNSUPPORTED"};
    }
    if (hasVideo && trimStartMs < 0) {
        return {false, "", "", {}, audience, fontId, clampedSize, "none", false, "INVALID_TRIM_BOUNDS"};
    }
    if (hasVideo && trimEndMs > 0 && trimEndMs <= trimStartMs) {
        return {false, "", "", {}, audience, fontId, clampedSize, "none", false, "INVALID_TRIM_BOUNDS"};
    }

    if (photoCount > 0 || hasVideo) {
        bgId = "none";
    } else if (shouldAutoRemoveBackground(bgId, text)) {
        bgId = "none";
        autoRemoved = true;
    }

    if (text.empty() && desc.empty() && photoCount == 0 && !hasVideo) {
        return {false, "", "", {}, audience, fontId, clampedSize, bgId, autoRemoved, "EMPTY_POST"};
    }

    auto tags = extractSanitizedHashtags(rawHashtags + " " + text + " " + desc);
    return {true, text, desc, tags, audience, fontId, clampedSize, bgId, autoRemoved, ""};
}

} // namespace telefam
