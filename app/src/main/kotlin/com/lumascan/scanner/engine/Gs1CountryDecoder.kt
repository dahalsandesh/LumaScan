package com.lumascan.scanner.engine

import com.lumascan.scanner.model.Gs1Origin

/**
 * Zero-latency offline GS1 barcode prefix decoder mapping retail GTIN/EAN/UPC barcodes
 * to their registered GS1 member organization country & flag emoji.
 */
object Gs1CountryDecoder {

  fun decode(rawCode: String, format: String? = null): Gs1Origin? {
    val digits = rawCode.trim()
    if (digits.isEmpty() || !digits.all { it.isDigit() }) return null

    // Ignore 2D formats unless explicitly numeric retail format
    if (format != null && format !in RETAIL_1D_FORMATS) {
      return null
    }

    val normalized13 = when (digits.length) {
      13 -> digits
      12 -> "0$digits" // UPC-A maps into GS1 000..099 namespace
      else -> return null
    }

    val prefix = normalized13.substring(0, 3).toIntOrNull() ?: return null
    return lookupPrefix(prefix)
  }

  private fun lookupPrefix(prefix: Int): Gs1Origin? = when (prefix) {
    in 0..19, in 30..39, in 60..139 -> Gs1Origin("USA / Canada", "🇺🇸")
    in 20..29, in 40..49, in 200..299 -> Gs1Origin("In-Store / Internal", "🏪")
    in 50..59 -> Gs1Origin("Coupons", "🏷️")
    in 300..379 -> Gs1Origin("France", "🇫🇷")
    380 -> Gs1Origin("Bulgaria", "🇧🇬")
    383 -> Gs1Origin("Slovenia", "🇸🇮")
    385 -> Gs1Origin("Croatia", "🇭🇷")
    387 -> Gs1Origin("Bosnia & Herzegovina", "🇧🇦")
    in 400..440 -> Gs1Origin("Germany", "🇩🇪")
    in 450..459, in 490..499 -> Gs1Origin("Japan", "🇯🇵")
    in 460..469 -> Gs1Origin("Russia", "🇷🇺")
    470 -> Gs1Origin("Kyrgyzstan", "🇰🇬")
    471 -> Gs1Origin("Taiwan", "🇹🇼")
    474 -> Gs1Origin("Estonia", "🇪🇪")
    475 -> Gs1Origin("Latvia", "🇱🇻")
    476 -> Gs1Origin("Azerbaijan", "🇦🇿")
    477 -> Gs1Origin("Lithuania", "🇱🇹")
    478 -> Gs1Origin("Uzbekistan", "🇺🇿")
    479 -> Gs1Origin("Sri Lanka", "🇱🇰")
    480 -> Gs1Origin("Philippines", "🇵🇭")
    481 -> Gs1Origin("Belarus", "🇧🇾")
    482 -> Gs1Origin("Ukraine", "🇺🇦")
    484 -> Gs1Origin("Moldova", "🇲🇩")
    485 -> Gs1Origin("Armenia", "🇦🇲")
    486 -> Gs1Origin("Georgia", "🇬🇪")
    487 -> Gs1Origin("Kazakhstan", "🇰🇿")
    489 -> Gs1Origin("Hong Kong", "🇭🇰")
    in 500..509 -> Gs1Origin("United Kingdom", "🇬🇧")
    520, 521 -> Gs1Origin("Greece", "🇬🇷")
    528 -> Gs1Origin("Lebanon", "🇱🇧")
    529 -> Gs1Origin("Cyprus", "🇨🇾")
    531 -> Gs1Origin("North Macedonia", "🇲🇰")
    535 -> Gs1Origin("Malta", "🇲🇹")
    539 -> Gs1Origin("Ireland", "🇮🇪")
    in 540..549 -> Gs1Origin("Belgium & Luxembourg", "🇧🇪")
    560 -> Gs1Origin("Portugal", "🇵🇹")
    569 -> Gs1Origin("Iceland", "🇮🇸")
    in 570..579 -> Gs1Origin("Denmark", "🇩🇰")
    590 -> Gs1Origin("Poland", "🇵🇱")
    594 -> Gs1Origin("Romania", "🇷🇴")
    599 -> Gs1Origin("Hungary", "🇭🇺")
    600, 601 -> Gs1Origin("South Africa", "🇿🇦")
    603 -> Gs1Origin("Ghana", "🇬🇭")
    608 -> Gs1Origin("Bahrain", "🇧🇭")
    609 -> Gs1Origin("Mauritius", "🇲🇺")
    611 -> Gs1Origin("Morocco", "🇲🇦")
    613 -> Gs1Origin("Algeria", "🇩🇿")
    615 -> Gs1Origin("Nigeria", "🇳🇬")
    616 -> Gs1Origin("Kenya", "🇰🇪")
    619 -> Gs1Origin("Tunisia", "🇹🇳")
    621 -> Gs1Origin("Syria", "🇸🇾")
    622 -> Gs1Origin("Egypt", "🇪🇬")
    624 -> Gs1Origin("Libya", "🇱🇾")
    625 -> Gs1Origin("Jordan", "🇯🇴")
    626 -> Gs1Origin("Iran", "🇮🇷")
    627 -> Gs1Origin("Kuwait", "🇰🇼")
    628 -> Gs1Origin("Saudi Arabia", "🇸🇦")
    629 -> Gs1Origin("UAE", "🇦🇪")
    in 640..649 -> Gs1Origin("Finland", "🇫🇮")
    in 690..699 -> Gs1Origin("China", "🇨🇳")
    in 700..709 -> Gs1Origin("Norway", "🇳🇴")
    729 -> Gs1Origin("Israel", "🇮🇱")
    in 730..739 -> Gs1Origin("Sweden", "🇸🇪")
    740 -> Gs1Origin("Guatemala", "🇬🇹")
    741 -> Gs1Origin("El Salvador", "🇸🇻")
    742 -> Gs1Origin("Honduras", "🇭🇳")
    743 -> Gs1Origin("Nicaragua", "🇳🇮")
    744 -> Gs1Origin("Costa Rica", "🇨🇷")
    745 -> Gs1Origin("Panama", "🇵🇦")
    746 -> Gs1Origin("Dominican Republic", "🇩🇴")
    750 -> Gs1Origin("Mexico", "🇲🇽")
    754, 755 -> Gs1Origin("Canada", "🇨🇦")
    759 -> Gs1Origin("Venezuela", "🇻🇪")
    in 760..769 -> Gs1Origin("Switzerland", "🇨🇭")
    770, 771 -> Gs1Origin("Colombia", "🇨🇴")
    773 -> Gs1Origin("Uruguay", "🇺🇾")
    775 -> Gs1Origin("Peru", "🇵🇪")
    777 -> Gs1Origin("Bolivia", "🇧🇴")
    778, 779 -> Gs1Origin("Argentina", "🇦🇷")
    780 -> Gs1Origin("Chile", "🇨🇱")
    784 -> Gs1Origin("Paraguay", "🇵🇾")
    786 -> Gs1Origin("Ecuador", "🇪🇨")
    789, 790 -> Gs1Origin("Brazil", "🇧🇷")
    in 800..839 -> Gs1Origin("Italy", "🇮🇹")
    in 840..849 -> Gs1Origin("Spain", "🇪🇸")
    850 -> Gs1Origin("Cuba", "🇨🇺")
    858 -> Gs1Origin("Slovakia", "🇸🇰")
    859 -> Gs1Origin("Czechia", "🇨🇿")
    860 -> Gs1Origin("Serbia", "🇷🇸")
    865 -> Gs1Origin("Mongolia", "🇲🇳")
    867 -> Gs1Origin("North Korea", "🇰🇵")
    868, 869 -> Gs1Origin("Turkey", "🇹🇷")
    in 870..879 -> Gs1Origin("Netherlands", "🇳🇱")
    880 -> Gs1Origin("South Korea", "🇰🇷")
    884 -> Gs1Origin("Cambodia", "🇰🇭")
    885 -> Gs1Origin("Thailand", "🇹🇭")
    888 -> Gs1Origin("Singapore", "🇸🇬")
    890 -> Gs1Origin("India", "🇮🇳")
    893 -> Gs1Origin("Vietnam", "🇻🇳")
    896 -> Gs1Origin("Pakistan", "🇵🇰")
    899 -> Gs1Origin("Indonesia", "🇮🇩")
    in 900..919 -> Gs1Origin("Austria", "🇦🇹")
    in 930..939 -> Gs1Origin("Australia", "🇦🇺")
    in 940..949 -> Gs1Origin("New Zealand", "🇳🇿")
    955 -> Gs1Origin("Malaysia", "🇲🇾")
    958 -> Gs1Origin("Macau", "🇲🇴")
    977 -> Gs1Origin("Serial Publication (ISSN)", "📰")
    978, 979 -> Gs1Origin("Book (ISBN-13)", "📚")
    else -> null
  }

  private val RETAIL_1D_FORMATS = setOf("EAN-13", "UPC-A", "EAN-8", "UPC-E")
}
