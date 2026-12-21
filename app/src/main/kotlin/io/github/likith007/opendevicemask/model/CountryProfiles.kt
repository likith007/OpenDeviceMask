package io.github.likith007.opendevicemask.model

object CountryProfiles {

    val all: List<CountryProfile> = listOf(
        CountryProfile("US", "\uD83C\uDDFA\uD83C\uDDF8", "United States (T-Mobile)", "USA", "XAA", "T-Mobile", "310", "260", "America/New_York", "en-US", "+1 (###) ###-####", "23456789"),
        CountryProfile("US", "\uD83C\uDDFA\uD83C\uDDF8", "United States (AT&T)", "USA", "ATT", "AT&T", "310", "410", "America/Chicago", "en-US", "+1 (###) ###-####", "23456789"),
        CountryProfile("US", "\uD83C\uDDFA\uD83C\uDDF8", "United States (Verizon)", "USA", "VZW", "Verizon", "311", "480", "America/Los_Angeles", "en-US", "+1 (###) ###-####", "23456789"),
        CountryProfile("IN", "\uD83C\uDDEE\uD83C\uDDF3", "India (Jio 5G)", "INDIA", "INS", "Jio 4G", "405", "861", "Asia/Kolkata", "en-IN", "+91 ##### #####", "6789"),
        CountryProfile("IN", "\uD83C\uDDEE\uD83C\uDDF3", "India (Airtel)", "INDIA", "INS", "airtel", "404", "45", "Asia/Kolkata", "en-IN", "+91 ##### #####", "6789"),
        CountryProfile("IN", "\uD83C\uDDEE\uD83C\uDDF3", "India (Vi)", "INDIA", "INS", "Vi India", "404", "86", "Asia/Kolkata", "en-IN", "+91 ##### #####", "6789"),
        CountryProfile("GB", "\uD83C\uDDEC\uD83C\uDDE7", "United Kingdom (EE)", "UK", "BTU", "EE", "234", "30", "Europe/London", "en-GB", "+44 7### ######", "123456789"),
        CountryProfile("GB", "\uD83C\uDDEC\uD83C\uDDE7", "United Kingdom (Vodafone)", "UK", "VOD", "vodafone UK", "234", "15", "Europe/London", "en-GB", "+44 7### ######", "123456789"),
        CountryProfile("DE", "\uD83C\uDDE9\uD83C\uDDEA", "Germany", "GERMANY", "DBT", "Telekom.de", "262", "01", "Europe/Berlin", "de-DE", "+49 151 ########", "123456789"),
        CountryProfile("FR", "\uD83C\uDDEB\uD83C\uDDF7", "France", "FRANCE", "XEF", "Orange F", "208", "01", "Europe/Paris", "fr-FR", "+33 6 ## ## ## ##", "123456789"),
        CountryProfile("JP", "\uD83C\uDDEF\uD83C\uDDF5", "Japan", "JAPAN", "XJP", "NTT DOCOMO", "440", "10", "Asia/Tokyo", "ja-JP", "+81 90-####-####", "123456789"),
        CountryProfile("KR", "\uD83C\uDDF0\uD83C\uDDF7", "South Korea", "KOREA", "KOO", "SKTelecom", "450", "05", "Asia/Seoul", "ko-KR", "+82 10-####-####", "23456789"),
        CountryProfile("SG", "\uD83C\uDDF8\uD83C\uDDEC", "Singapore", "SINGAPORE", "XSP", "Singtel", "525", "01", "Asia/Singapore", "en-SG", "+65 #### ####", "89"),
        CountryProfile("AU", "\uD83C\uDDE6\uD83C\uDDFA", "Australia", "AUSTRALIA", "XSA", "Telstra", "505", "01", "Australia/Sydney", "en-AU", "+61 4## ### ###", "123456789"),
        CountryProfile("CA", "\uD83C\uDDE8\uD83C\uDDE6", "Canada", "CANADA", "XAC", "Rogers", "302", "720", "America/Toronto", "en-CA", "+1 (###) ###-####", "23456789"),
        CountryProfile("BR", "\uD83C\uDDE7\uD83C\uDDF7", "Brazil", "BRAZIL", "ZTO", "Vivo", "724", "06", "America/Sao_Paulo", "pt-BR", "+55 11 9####-####", "6789"),
        CountryProfile("AE", "\uD83C\uDDE6\uD83C\uDDEA", "United Arab Emirates", "UAE", "XSG", "e&", "424", "02", "Asia/Dubai", "en-AE", "+971 50 ### ####", "23456789"),
        CountryProfile("SA", "\uD83C\uDDF8\uD83C\uDDE6", "Saudi Arabia", "SAUDI", "KSA", "stc", "420", "01", "Asia/Riyadh", "ar-SA", "+966 5# ### ####", "123456789"),
        CountryProfile("ID", "\uD83C\uDDEE\uD83C\uDDE9", "Indonesia", "INDONESIA", "XID", "Telkomsel", "510", "10", "Asia/Jakarta", "id-ID", "+62 812-####-####", "123456789"),
        CountryProfile("MY", "\uD83C\uDDF2\uD83C\uDDFE", "Malaysia", "MALAYSIA", "XME", "Maxis", "502", "12", "Asia/Kuala_Lumpur", "ms-MY", "+60 12-### ####", "123456789"),
        CountryProfile("TH", "\uD83C\uDDF9\uD83C\uDDED", "Thailand", "THAILAND", "THL", "AIS", "520", "03", "Asia/Bangkok", "th-TH", "+66 8# ### ####", "123456789"),
        CountryProfile("NL", "\uD83C\uDDF3\uD83C\uDDF1", "Netherlands", "NETHERLANDS", "PHN", "KPN", "204", "08", "Europe/Amsterdam", "nl-NL", "+31 6 ########", "123456789"),
        CountryProfile("ES", "\uD83C\uDDEA\uD83C\uDDF8", "Spain", "SPAIN", "PHE", "Movistar", "214", "07", "Europe/Madrid", "es-ES", "+34 6## ### ###", "123456789"),
        CountryProfile("IT", "\uD83C\uDDEE\uD83C\uDDF9", "Italy", "ITALY", "ITV", "TIM", "222", "01", "Europe/Rome", "it-IT", "+39 3## ### ####", "23456789")
    )

    val default: CountryProfile = all.first()

    fun byIso(iso: String?): CountryProfile =
        all.firstOrNull { it.iso.equals(iso, ignoreCase = true) } ?: default

    fun byIsoAndOperator(iso: String?, operatorName: String?): CountryProfile {
        if (!operatorName.isNullOrBlank()) {
            all.firstOrNull {
                it.iso.equals(iso, ignoreCase = true) && it.operatorName.equals(operatorName, ignoreCase = true)
            }?.let { return it }
        }
        return byIso(iso)
    }
}
