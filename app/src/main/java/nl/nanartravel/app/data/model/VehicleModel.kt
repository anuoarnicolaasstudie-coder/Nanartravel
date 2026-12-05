package nl.nanartravel.app.data.model

/** All pre-rendered Dutch transit 3D models available for Live Updates and map markers. */
enum class VehicleModel {
    NS_IC,
    NS_ICNG,
    NS_SPR,
    NS_SNG,
    UOV_BUS,
    UOV_TRAM,
    GVB_BUS,
    GVB_TRAM,
    GVB_METRO,
    HTM_BUS,
    HTM_TRAM,
    RET_BUS,
    RET_TRAM,
    RET_METRO,
    RNET_BUS,
    ARRIVA_BUS,
    CONNEXXION_BUS,
    ARRIVA_FLIRT,
    KEOLIS_BLAUWNET_FLIRT,
}

/** Shared matching rules mapping a transit leg or live vehicle marker to a [VehicleModel]. */
object VehicleModels {
    private val RnetColorOperators = setOf(
        Operator.EBS,
        Operator.CONNEXXION,
        Operator.QBUZZ,
        Operator.ARRIVA,
        Operator.OTHER,
    )

    fun of(
        mode: TransitMode?,
        operator: Operator? = null,
        color: Long? = null,
        lineName: String? = null,
        operatorName: String? = null,
        trainType: String? = null,
    ): VehicleModel? {
        if (mode == null || mode == TransitMode.WALK || mode == TransitMode.BIKE) return null
        if (mode.isTrain) {
            val resolved = operator ?: Operator.NS.takeIf { color == Operator.NS.brandColor }
            return when {
                resolved == Operator.NS -> nsTrain(mode, lineName, trainType)
                resolved == Operator.ARRIVA -> VehicleModel.ARRIVA_FLIRT
                (resolved == Operator.OTHER || resolved == null) &&
                    operatorName?.uppercase()?.let { "KEOLIS" in it || "BLAUWNET" in it } == true ->
                    VehicleModel.KEOLIS_BLAUWNET_FLIRT
                else -> null
            }
        }
        return when (mode) {
            TransitMode.METRO -> when (operator) {
                Operator.GVB -> VehicleModel.GVB_METRO
                Operator.RET -> VehicleModel.RET_METRO
                else -> null
            }
            TransitMode.TRAM -> when (operator) {
                Operator.UOV -> VehicleModel.UOV_TRAM
                Operator.GVB -> VehicleModel.GVB_TRAM
                Operator.HTM -> VehicleModel.HTM_TRAM
                Operator.RET -> VehicleModel.RET_TRAM
                else -> null
            }
            TransitMode.BUS -> busModel(operator, color, lineName, operatorName)
            else -> null
        }
    }

    private fun nsTrain(mode: TransitMode, lineName: String?, trainType: String?): VehicleModel {
        val stock = trainType?.uppercase().orEmpty()
        val line = lineName?.uppercase().orEmpty()
        return when {
            "ICNG" in stock || "ICNG" in line || line.hasWord("ICD") || "INTERCITY DIRECT" in line -> VehicleModel.NS_ICNG
            "SNG" in stock || line.hasWord("SNG") -> VehicleModel.NS_SNG
            "SLT" in stock || line.hasWord("SLT") -> VehicleModel.NS_SPR
            "VIRM" in stock || line.hasWord("VIRM") -> VehicleModel.NS_IC
            mode == TransitMode.INTERCITY -> VehicleModel.NS_IC
            else -> VehicleModel.NS_SPR
        }
    }

    private fun busModel(operator: Operator?, color: Long?, lineName: String?, operatorName: String?): VehicleModel? {
        val rnetText = listOf(lineName, operatorName).any {
            it != null && ("R-NET" in it.uppercase() || "RNET" in it.uppercase())
        }
        if (rnetText || (operator in RnetColorOperators && color != null && isRnetRed(color))) {
            return VehicleModel.RNET_BUS
        }
        return when (operator) {
            Operator.UOV -> VehicleModel.UOV_BUS
            Operator.GVB -> VehicleModel.GVB_BUS
            Operator.HTM -> VehicleModel.HTM_BUS
            Operator.RET -> VehicleModel.RET_BUS
            Operator.ARRIVA -> VehicleModel.ARRIVA_BUS
            Operator.CONNEXXION -> VehicleModel.CONNEXXION_BUS
            else -> null
        }
    }

    private fun isRnetRed(argb: Long): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return r >= 0xC0 && g <= 0x35 && b <= 0x35
    }

    private fun String.hasWord(word: String): Boolean = Regex("\\b$word\\b").containsMatchIn(this)
}
