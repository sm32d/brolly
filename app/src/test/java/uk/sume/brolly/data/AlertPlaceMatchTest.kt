package uk.sume.brolly.data

import org.junit.Assert.*
import org.junit.Test

class AlertPlaceMatchTest {
    private val here = Place("here", "Town", countryCode = "US", lat = 0.0, lon = 0.0)
    private val sg = Place("here", "Yishun", lat = 1.42, lon = 103.83)
    private val areas = listOf(Singapore.ForecastArea("A", 1.40, 103.83), Singapore.ForecastArea("B", 1.441, 103.83))

    @Test fun sameAreaPrefersActivePlaceEvenTwoKmAway() {
        val active = sg.copy(id = "old", lat = 1.40, rainAlerts = true, name = "Home")
        assertEquals(active, sg.savedAlertMatch(listOf(sg.copy(id = "new"), active), areas))
    }

    @Test fun sameNameAcrossAreaBoundaryDoesNotMatch() {
        assertNull(sg.savedAlertMatch(listOf(sg.copy(id = "saved", lat = 1.421)), areas))
    }

    @Test fun missingMetadataOnlyConfirmsExactSpot() {
        val exact = sg.copy(id = "saved")
        assertEquals(exact, sg.savedAlertMatch(listOf(exact), emptyList()))
        assertNull(sg.savedAlertMatch(listOf(exact.copy(lat = 1.41)), emptyList()))
    }

    @Test fun proximityAloneWorksWithinOneKm() {
        val near = here.copy(id = "near", name = "Other", lat = .008)
        assertEquals(near, here.savedAlertMatch(listOf(near), emptyList()))
        assertNull(here.savedAlertMatch(listOf(near.copy(lat = .010)), emptyList()))
    }

    @Test fun extendedRangeRequiresLocalityAndCountry() {
        val same = here.copy(id = "saved", name = "TOWN", lat = .026)
        assertEquals(same, here.savedAlertMatch(listOf(same), emptyList()))
        assertNull(here.savedAlertMatch(listOf(same.copy(countryCode = "CA")), emptyList()))
        assertNull(here.savedAlertMatch(listOf(same.copy(countryCode = "")), emptyList()))
        assertNull(here.savedAlertMatch(listOf(same.copy(lat = .028)), emptyList()))
    }
}
