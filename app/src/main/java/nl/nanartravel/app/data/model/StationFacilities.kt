package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable
import nl.nanartravel.app.data.remote.NsOvFietsResponse
import nl.nanartravel.app.data.remote.NsPlacesResponse

/** Live OV-fiets bike availability and station facilities from NS `places-api/v2`. */
@Immutable
data class StationFacilities(
    val ovFietsBikes: Int? = null,
    val facilityNames: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = ovFietsBikes == null && facilityNames.isEmpty()

    companion object {
        fun of(ovFiets: NsOvFietsResponse?, places: NsPlacesResponse?): StationFacilities {
            val bikes = ovFiets?.payload.orEmpty().flatMap { loc ->
                val sub = loc.locations.orEmpty().mapNotNull { it.extra?.rentalBikes?.toIntOrNull() }
                sub.ifEmpty { listOfNotNull(loc.extra?.rentalBikes?.toIntOrNull()) }
            }.takeIf { it.isNotEmpty() }?.sum()

            val names = places?.payload.orEmpty()
                .flatMap { group ->
                    group.locations.orEmpty().mapNotNull { it.name?.trim() }
                        .ifEmpty { listOfNotNull(group.name?.trim()) }
                }
                .filter { it.isNotBlank() }
                .distinct()
                .take(4)

            return StationFacilities(ovFietsBikes = bikes, facilityNames = names)
        }
    }
}
