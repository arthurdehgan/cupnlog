package app.cupnlog

import app.cupnlog.data.DescriptorVocabulary
import app.cupnlog.data.RatingField
import app.cupnlog.data.SensoryLexicon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SensoryLexiconTest {

    @Test
    fun all_ids_across_entire_catalog_are_unique_lowercase_ascii() {
        val collected = ArrayList<String>()
        for (family in SensoryLexicon.flavorWheelFamilies) {
            collected.add(family.id)
            for (sub in family.subcategories) {
                collected.add(sub.id)
                for (note in sub.notes) {
                    collected.add(note.id)
                }
            }
        }
        for (opt in SensoryLexicon.mouthfeelOptions) {
            collected.add(opt.id)
            opt.subOptions.forEach { collected.add(it.id) }
        }
        SensoryLexicon.aftertasteOptions.forEach { collected.add(it.id) }
        SensoryLexicon.acidityGroups.flatMap { it.options }.forEach { collected.add(it.id) }
        SensoryLexicon.sweetnessOptions.forEach { collected.add(it.id) }

        assertEquals(collected.size, collected.toSet().size, "Duplicate descriptor ID found")
        assertEquals(collected.size, SensoryLexicon.allDescriptors.size)

        val validIdRegex = Regex("^[a-z][a-z0-9_]{1,23}$")
        for (id in collected) {
            assertTrue(validIdRegex.matches(id), "Invalid descriptor ID format: $id")
            val info = assertNotNull(SensoryLexicon.descriptorById(id), "Missing lookup for $id")
            assertEquals(id, info.id)
            assertTrue(info.label.isNotBlank(), "Blank label for $id")
        }
    }

    @Test
    fun flavor_wheel_has_nine_official_families_and_consistent_metadata() {
        assertEquals(9, SensoryLexicon.flavorWheelFamilies.size)
        for (family in SensoryLexicon.flavorWheelFamilies) {
            assertTrue(family.subcategories.isNotEmpty(), "Family ${family.id} has no subcategories")
            val familyInfo = assertNotNull(SensoryLexicon.descriptorById(family.id))
            assertEquals(DescriptorVocabulary.FLAVOR_WHEEL, familyInfo.vocabulary)
            assertEquals(family.colorArgb, familyInfo.colorArgb)
            assertEquals(family.id, familyInfo.familyId)

            assertTrue(family.emoji.isNotBlank(), "Blank emoji for ${family.id}")
            for (sub in family.subcategories) {
                assertTrue(sub.emoji.isNotBlank(), "Blank emoji for ${sub.id}")
                assertTrue(
                    sub.notes.size != 1,
                    "Subcategory ${sub.id} has only 1 child; collapse it to its parent",
                )
                val subInfo = assertNotNull(SensoryLexicon.descriptorById(sub.id))
                assertEquals(DescriptorVocabulary.FLAVOR_WHEEL, subInfo.vocabulary)
                assertEquals(family.colorArgb, subInfo.colorArgb)
                assertEquals(family.id, subInfo.familyId)

                for (note in sub.notes) {
                    val noteInfo = assertNotNull(SensoryLexicon.descriptorById(note.id))
                    assertEquals(DescriptorVocabulary.FLAVOR_WHEEL, noteInfo.vocabulary)
                    assertEquals(family.colorArgb, noteInfo.colorArgb)
                    assertEquals(family.id, noteInfo.familyId)
                }
            }
        }
    }

    @Test
    fun orders_are_strictly_increasing() {
        val orders = SensoryLexicon.allDescriptors.map { it.order }
        assertEquals((0 until orders.size).toList(), orders)
    }

    @Test
    fun is_valid_for_scopes_descriptors_by_field() {
        val wheelFields = setOf(RatingField.DRY_AROMA, RatingField.AROMA, RatingField.FLAVOR)
        for (field in RatingField.entries) {
            assertEquals(field in wheelFields, SensoryLexicon.isValidFor(field, "fw_fruity"), "$field")
            assertEquals(field in wheelFields, SensoryLexicon.isValidFor(field, "fw_berry"), "$field")
            assertEquals(field in wheelFields, SensoryLexicon.isValidFor(field, "fw_blueberry"), "$field")
            assertEquals(field in wheelFields, SensoryLexicon.isValidFor(field, "fw_black_tea"), "$field")

            assertEquals(field == RatingField.MOUTHFEEL, SensoryLexicon.isValidFor(field, "mf_smooth"), "$field")
            assertEquals(field == RatingField.MOUTHFEEL, SensoryLexicon.isValidFor(field, "mf_silky"), "$field")
            assertEquals(field == RatingField.MOUTHFEEL, SensoryLexicon.isValidFor(field, "mf_gritty"), "$field")

            assertEquals(field == RatingField.AFTERTASTE, SensoryLexicon.isValidFor(field, "at_clean"), "$field")

            assertEquals(field == RatingField.ACIDITY, SensoryLexicon.isValidFor(field, "ac_sweet_juicy"), "$field")
            assertEquals(field == RatingField.ACIDITY, SensoryLexicon.isValidFor(field, "ac_citric"), "$field")

            assertEquals(field == RatingField.SWEETNESS, SensoryLexicon.isValidFor(field, "sw_honey"), "$field")

            assertFalse(SensoryLexicon.isValidFor(field, "unknown_id"), "$field")
            assertFalse(SensoryLexicon.isValidFor(field, ""), "$field")
        }

        // Overall never accepts any descriptor.
        assertFalse(SensoryLexicon.supportsDescriptors(RatingField.OVERALL))
        for (descriptor in SensoryLexicon.allDescriptors) {
            assertFalse(SensoryLexicon.isValidFor(RatingField.OVERALL, descriptor.id))
        }
    }

    @Test
    fun mouthfeel_sub_options_link_parent_and_children() {
        assertEquals(
            setOf("mf_silky", "mf_velvety", "mf_syrupy", "mf_creamy"),
            SensoryLexicon.subOptionIds("mf_smooth"),
        )
        assertEquals(
            setOf("mf_gritty", "mf_chalky", "mf_sandy"),
            SensoryLexicon.subOptionIds("mf_rough"),
        )
        assertTrue(SensoryLexicon.subOptionIds("mf_oily").isEmpty())
        assertEquals("mf_smooth", SensoryLexicon.descriptorById("mf_silky")?.parentId)
        assertEquals("mf_rough", SensoryLexicon.descriptorById("mf_chalky")?.parentId)
        assertNull(SensoryLexicon.descriptorById("mf_oily")?.parentId)
    }

    @Test
    fun search_flavor_wheel_matches_all_three_tiers_case_insensitively() {
        assertTrue(SensoryLexicon.searchFlavorWheel("").isEmpty())
        assertTrue(SensoryLexicon.searchFlavorWheel("   ").isEmpty())

        // Tier 1 family
        val fruity = SensoryLexicon.searchFlavorWheel("FRUITY")
        assertTrue(fruity.any { it.id == "fw_fruity" && it.tier == 1 && !it.emoji.isNullOrBlank() })

        // Tier 2 subcategory (leaf subcategory without children)
        val tea = SensoryLexicon.searchFlavorWheel("black tea")
        assertEquals(listOf("fw_black_tea"), tea.map { it.id })
        assertEquals(2, tea.single().tier)
        assertEquals("Floral", tea.single().familyLabel)
        assertNotNull(tea.single().emoji)

        // Tier 3 leaf note
        val blue = SensoryLexicon.searchFlavorWheel("blue")
        assertEquals(listOf("fw_blueberry"), blue.map { it.id })
        assertEquals(3, blue.single().tier)
        assertEquals("Fruity", blue.single().familyLabel)
        assertEquals("Berry", blue.single().subcategoryLabel)
        assertNull(blue.single().emoji)

        // Prefix matches sort before mid-string matches
        val apple = SensoryLexicon.searchFlavorWheel("apple")
        assertEquals(listOf("fw_apple", "fw_pineapple"), apple.map { it.id })

        // Fixed-vocabulary attributes are not returned by Flavour Wheel search
        assertTrue(SensoryLexicon.searchFlavorWheel("silky").isEmpty())
        assertTrue(SensoryLexicon.searchFlavorWheel("citric").isEmpty())
    }

    @Test
    fun sca_only_flags_gate_acid_types_and_mouthfeel_sub_options_without_breaking_validation() {
        val characterGroup = SensoryLexicon.acidityGroups.first { it.title == "Character" }
        val acidTypeGroup = SensoryLexicon.acidityGroups.first { it.title == "Acid type" }
        assertFalse(characterGroup.scaOnly)
        assertTrue(characterGroup.options.none { it.scaOnly })
        assertTrue(acidTypeGroup.scaOnly)
        assertEquals(
            listOf("ac_citric", "ac_malic", "ac_phosphoric", "ac_tartaric", "ac_lactic", "ac_acetic"),
            acidTypeGroup.options.map { it.id },
        )

        // All 5 top-level mouthfeel terms remain available by default;
        // Smooth and Rough texture sub-options are gated by scaOnly.
        assertEquals(5, SensoryLexicon.mouthfeelOptions.size)
        assertTrue(SensoryLexicon.mouthfeelOptions.none { it.scaOnly })
        val smooth = SensoryLexicon.mouthfeelOptions.first { it.id == "mf_smooth" }
        val rough = SensoryLexicon.mouthfeelOptions.first { it.id == "mf_rough" }
        assertEquals(4, smooth.subOptions.size)
        assertEquals(3, rough.subOptions.size)
        assertTrue(smooth.subOptions.all { it.scaOnly })
        assertTrue(rough.subOptions.all { it.scaOnly })

        // Backward-compatibility invariant: every scaOnly ID remains valid and resolvable.
        for (opt in acidTypeGroup.options) {
            assertTrue(SensoryLexicon.isValidFor(RatingField.ACIDITY, opt.id), opt.id)
            assertNotNull(SensoryLexicon.descriptorById(opt.id), opt.id)
        }
        for (opt in smooth.subOptions + rough.subOptions) {
            assertTrue(SensoryLexicon.isValidFor(RatingField.MOUTHFEEL, opt.id), opt.id)
            assertNotNull(SensoryLexicon.descriptorById(opt.id), opt.id)
        }
    }
}
