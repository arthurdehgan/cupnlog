package app.cupnlog.data

/** A Tier-3 leaf note on the SCA / WCR Coffee Taster's Flavour Wheel. */
data class FlavorNote(
    val id: String,
    val label: String,
)

/** A Tier-2 subcategory on the Flavour Wheel, with optional Tier-3 notes. */
data class FlavorSubcategory(
    val id: String,
    val label: String,
    val emoji: String,
    val notes: List<FlavorNote> = emptyList(),
)

/** A Tier-1 family on the Flavour Wheel with its official SCA wheel colour. */
data class FlavorFamily(
    val id: String,
    val label: String,
    val emoji: String,
    val colorArgb: Long,
    val subcategories: List<FlavorSubcategory>,
)

/** A quality descriptor chip for a fixed-vocabulary attribute, with optional child chips. */
data class QualityOption(
    val id: String,
    val label: String,
    val subOptions: List<QualityOption> = emptyList(),
    /** True for detailed SCA vocabulary hidden unless the user enables Detailed SCA wording. */
    val scaOnly: Boolean = false,
)

/** A labelled group of quality options (used for Acidity: Character vs Acid type). */
data class QualityGroup(
    val title: String,
    val options: List<QualityOption>,
    /** True for detailed SCA groups hidden unless the user enables Detailed SCA wording. */
    val scaOnly: Boolean = false,
)

/** Which sensory vocabulary a descriptor belongs to. */
enum class DescriptorVocabulary {
    FLAVOR_WHEEL,
    MOUTHFEEL,
    AFTERTASTE,
    ACIDITY,
    SWEETNESS,
}

/** Resolved metadata for any descriptor ID across the lexicon. */
data class DescriptorInfo(
    val id: String,
    val label: String,
    val vocabulary: DescriptorVocabulary,
    /** Official SCA wheel colour for Flavour Wheel items; null for fixed-vocabulary attributes. */
    val colorArgb: Long? = null,
    /** Tier-1 Flavour Wheel family ID for wheel items; null for fixed-vocabulary attributes. */
    val familyId: String? = null,
    /** Parent option ID for nested chips (e.g. `mf_silky` -> `mf_smooth`). */
    val parentId: String? = null,
    /** Stable 0-based order across the lexicon for deterministic display/sorting. */
    val order: Int,
)

/** A search hit within the 3-tier Flavour Wheel. */
data class FlavorSearchMatch(
    val id: String,
    val label: String,
    /** Emoji badge for Tier-1 families and Tier-2 subcategories; null for Tier-3 leaf notes. */
    val emoji: String? = null,
    val familyId: String,
    val familyLabel: String,
    val subcategoryLabel: String? = null,
    val colorArgb: Long,
    /** 1 = family, 2 = subcategory, 3 = leaf note. */
    val tier: Int,
)

/**
 * Single source of truth for SCA 103-2024 / WCR quality descriptors and the
 * Coffee Taster's Flavour Wheel. Every descriptor has a short, immutable
 * lowercase ASCII ID used in JSON storage and QR payloads.
 */
object SensoryLexicon {

    /** Safety cap on descriptors stored or imported per attribute field. */
    const val MAX_DESCRIPTORS_PER_FIELD = 12

    val flavorWheelFamilies: List<FlavorFamily> = listOf(
        FlavorFamily(
            id = "fw_fruity",
            label = "Fruity",
            emoji = "\uD83C\uDF52",
            colorArgb = 0xFFDA1D23L,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_berry",
                    label = "Berry",
                    emoji = "\uD83C\uDF53",
                    notes = listOf(
                        FlavorNote("fw_blackberry", "Blackberry"),
                        FlavorNote("fw_raspberry", "Raspberry"),
                        FlavorNote("fw_blueberry", "Blueberry"),
                        FlavorNote("fw_strawberry", "Strawberry"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_dried_fruit",
                    label = "Dried Fruit",
                    emoji = "\uD83C\uDF47",
                    notes = listOf(
                        FlavorNote("fw_raisin", "Raisin"),
                        FlavorNote("fw_prune", "Prune"),
                        FlavorNote("fw_fig", "Fig"),
                        FlavorNote("fw_date", "Date"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_citrus",
                    label = "Citrus Fruit",
                    emoji = "\uD83C\uDF4B",
                    notes = listOf(
                        FlavorNote("fw_grapefruit", "Grapefruit"),
                        FlavorNote("fw_orange", "Orange"),
                        FlavorNote("fw_lemon", "Lemon"),
                        FlavorNote("fw_lime", "Lime"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_other_fruit",
                    label = "Other Fruit",
                    emoji = "\uD83C\uDF51",
                    notes = listOf(
                        FlavorNote("fw_apple", "Apple"),
                        FlavorNote("fw_pear", "Pear"),
                        FlavorNote("fw_peach", "Peach"),
                        FlavorNote("fw_cherry", "Cherry"),
                        FlavorNote("fw_grape", "Grape"),
                        FlavorNote("fw_pineapple", "Pineapple"),
                        FlavorNote("fw_mango", "Mango"),
                        FlavorNote("fw_coconut", "Coconut"),
                        FlavorNote("fw_pomegranate", "Pomegranate"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_floral",
            label = "Floral",
            emoji = "\uD83C\uDF38",
            colorArgb = 0xFFE0719CL,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_black_tea",
                    label = "Black Tea",
                    emoji = "\uD83C\uDF75",
                ),
                FlavorSubcategory(
                    id = "fw_floral_notes",
                    label = "Flowers",
                    emoji = "\uD83D\uDC90",
                    notes = listOf(
                        FlavorNote("fw_jasmine", "Jasmine"),
                        FlavorNote("fw_rose", "Rose"),
                        FlavorNote("fw_chamomile", "Chamomile"),
                        FlavorNote("fw_orange_blossom", "Orange Blossom"),
                        FlavorNote("fw_hibiscus", "Hibiscus"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_sweet",
            label = "Sweet",
            emoji = "\uD83C\uDF6F",
            colorArgb = 0xFFE65832L,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_brown_sugar",
                    label = "Brown Sugar",
                    emoji = "\uD83C\uDF6F",
                    notes = listOf(
                        FlavorNote("fw_caramel", "Caramel"),
                        FlavorNote("fw_honey", "Honey"),
                        FlavorNote("fw_maple", "Maple Syrup"),
                        FlavorNote("fw_molasses", "Molasses"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_vanilla",
                    label = "Vanilla",
                    emoji = "\uD83C\uDF66",
                ),
                FlavorSubcategory(
                    id = "fw_sweet_aromatics",
                    label = "Sweet Aromatics",
                    emoji = "\uD83C\uDF6C",
                    notes = listOf(
                        FlavorNote("fw_cotton_candy", "Cotton Candy"),
                        FlavorNote("fw_marshmallow", "Marshmallow"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_nutty_cocoa",
            label = "Nutty / Cocoa",
            emoji = "\uD83C\uDF6B",
            colorArgb = 0xFFA87B64L,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_nutty",
                    label = "Nutty",
                    emoji = "\uD83E\uDD5C",
                    notes = listOf(
                        FlavorNote("fw_almond", "Almond"),
                        FlavorNote("fw_hazelnut", "Hazelnut"),
                        FlavorNote("fw_peanut", "Peanut"),
                        FlavorNote("fw_walnut", "Walnut"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_cocoa",
                    label = "Cocoa",
                    emoji = "\uD83C\uDF6B",
                    notes = listOf(
                        FlavorNote("fw_milk_choc", "Milk Chocolate"),
                        FlavorNote("fw_dark_choc", "Dark Chocolate"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_spices",
            label = "Spices",
            emoji = "\uD83C\uDF36\uFE0F",
            colorArgb = 0xFFAD213EL,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_brown_spice",
                    label = "Brown Spice",
                    emoji = "\u2728",
                    notes = listOf(
                        FlavorNote("fw_cinnamon", "Cinnamon"),
                        FlavorNote("fw_clove", "Clove"),
                        FlavorNote("fw_nutmeg", "Nutmeg"),
                        FlavorNote("fw_anise", "Anise"),
                        FlavorNote("fw_cardamom", "Cardamom"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_pepper",
                    label = "Pungent / Pepper",
                    emoji = "\uD83C\uDF36\uFE0F",
                    notes = listOf(
                        FlavorNote("fw_black_pepper", "Black Pepper"),
                        FlavorNote("fw_ginger", "Ginger"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_roasted",
            label = "Roasted",
            emoji = "\uD83D\uDD25",
            colorArgb = 0xFFC94930L,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_cereal",
                    label = "Cereal",
                    emoji = "\uD83C\uDF3E",
                    notes = listOf(
                        FlavorNote("fw_grain", "Grain"),
                        FlavorNote("fw_malt", "Malt"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_burnt",
                    label = "Burnt",
                    emoji = "\uD83D\uDD25",
                    notes = listOf(
                        FlavorNote("fw_smoky", "Smoky"),
                        FlavorNote("fw_ashy", "Ashy"),
                        FlavorNote("fw_acrid", "Acrid"),
                        FlavorNote("fw_brown_roast", "Brown Roast"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_tobacco",
                    label = "Tobacco",
                    emoji = "\uD83C\uDF42",
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_green",
            label = "Green / Vegetative",
            emoji = "\uD83C\uDF3F",
            colorArgb = 0xFF187A2FL,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_herbal",
                    label = "Fresh / Herbal",
                    emoji = "\uD83C\uDF3F",
                    notes = listOf(
                        FlavorNote("fw_herb_like", "Herb-like"),
                        FlavorNote("fw_dark_green", "Dark Green"),
                        FlavorNote("fw_olive_oil", "Olive Oil"),
                        FlavorNote("fw_mint", "Mint"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_vegetative",
                    label = "Vegetative",
                    emoji = "\uD83C\uDF31",
                    notes = listOf(
                        FlavorNote("fw_under_ripe", "Under-ripe"),
                        FlavorNote("fw_peapod", "Peapod"),
                        FlavorNote("fw_hay_like", "Hay-like"),
                        FlavorNote("fw_raw", "Raw"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_sour_ferm",
            label = "Sour / Fermented",
            emoji = "\uD83C\uDF77",
            colorArgb = 0xFFEBB40FL,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_fermented",
                    label = "Fermented",
                    emoji = "\uD83C\uDF77",
                    notes = listOf(
                        FlavorNote("fw_winey", "Winey"),
                        FlavorNote("fw_whiskey", "Whiskey"),
                        FlavorNote("fw_overripe", "Overripe"),
                        FlavorNote("fw_boozy", "Boozy"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_sour",
                    label = "Sour",
                    emoji = "\uD83C\uDF4B",
                    notes = listOf(
                        FlavorNote("fw_sour_arom", "Sour Aromatics"),
                        FlavorNote("fw_vinegar", "Vinegar / Acetic"),
                    ),
                ),
            ),
        ),
        FlavorFamily(
            id = "fw_other",
            label = "Other",
            emoji = "\uD83D\uDCC4",
            colorArgb = 0xFF0AA3B5L,
            subcategories = listOf(
                FlavorSubcategory(
                    id = "fw_papery_musty",
                    label = "Papery / Musty",
                    emoji = "\uD83D\uDCC4",
                    notes = listOf(
                        FlavorNote("fw_papery", "Papery"),
                        FlavorNote("fw_cardboard", "Cardboard"),
                        FlavorNote("fw_woody", "Woody"),
                        FlavorNote("fw_earthy", "Earthy"),
                        FlavorNote("fw_musty", "Musty"),
                    ),
                ),
                FlavorSubcategory(
                    id = "fw_chemical",
                    label = "Chemical",
                    emoji = "\u2697\uFE0F",
                    notes = listOf(
                        FlavorNote("fw_rubber", "Rubber"),
                        FlavorNote("fw_medicinal", "Medicinal"),
                        FlavorNote("fw_skunky", "Skunky"),
                    ),
                ),
            ),
        ),
    )

    /** Official SCA 103-2024 Mouthfeel CATA 5 terms + optional sub-chips under Smooth & Rough. */
    val mouthfeelOptions: List<QualityOption> = listOf(
        QualityOption(
            id = "mf_smooth",
            label = "Smooth",
            subOptions = listOf(
                QualityOption("mf_silky", "Silky", scaOnly = true),
                QualityOption("mf_velvety", "Velvety", scaOnly = true),
                QualityOption("mf_syrupy", "Syrupy", scaOnly = true),
                QualityOption("mf_creamy", "Creamy", scaOnly = true),
            ),
        ),
        QualityOption(
            id = "mf_rough",
            label = "Rough",
            subOptions = listOf(
                QualityOption("mf_gritty", "Gritty", scaOnly = true),
                QualityOption("mf_chalky", "Chalky", scaOnly = true),
                QualityOption("mf_sandy", "Sandy", scaOnly = true),
            ),
        ),
        QualityOption("mf_oily", "Oily"),
        QualityOption("mf_drying", "Mouth-drying"),
        QualityOption("mf_metallic", "Metallic"),
    )

    /** Finish character chips for Aftertaste. */
    val aftertasteOptions: List<QualityOption> = listOf(
        QualityOption("at_clean", "Clean"),
        QualityOption("at_sweet", "Sweet"),
        QualityOption("at_lingering", "Lingering"),
        QualityOption("at_short", "Short"),
        QualityOption("at_juicy", "Juicy"),
        QualityOption("at_dry", "Dry"),
        QualityOption("at_bitter", "Bitter"),
        QualityOption("at_coating", "Coating"),
    )

    /** SCA 103 character + WCR / specialty organic acids for Acidity. */
    val acidityGroups: List<QualityGroup> = listOf(
        QualityGroup(
            title = "Character",
            options = listOf(
                QualityOption("ac_sweet_juicy", "Sweet / Juicy"),
                QualityOption("ac_bright", "Bright"),
                QualityOption("ac_dry_tart", "Dry / Tart"),
                QualityOption("ac_winey", "Winey"),
            ),
        ),
        QualityGroup(
            title = "Acid type",
            scaOnly = true,
            options = listOf(
                QualityOption("ac_citric", "Citric"),
                QualityOption("ac_malic", "Malic"),
                QualityOption("ac_phosphoric", "Phosphoric"),
                QualityOption("ac_tartaric", "Tartaric"),
                QualityOption("ac_lactic", "Lactic"),
                QualityOption("ac_acetic", "Acetic"),
            ),
        ),
    )

    /** WCR Sweet-wedge chips for Sweetness. */
    val sweetnessOptions: List<QualityOption> = listOf(
        QualityOption("sw_brown_sugar", "Brown Sugar"),
        QualityOption("sw_caramel", "Caramel"),
        QualityOption("sw_honey", "Honey"),
        QualityOption("sw_cane_sugar", "Cane Sugar"),
        QualityOption("sw_maple", "Maple"),
        QualityOption("sw_molasses", "Molasses"),
        QualityOption("sw_vanilla", "Vanilla"),
        QualityOption("sw_fruity_jammy", "Fruity / Jammy"),
    )

    private val allSearchableWheelItems: List<FlavorSearchMatch>
    private val byId: Map<String, DescriptorInfo>
    private val subOptionIdsByParent: Map<String, Set<String>>

    init {
        val map = LinkedHashMap<String, DescriptorInfo>()
        val searchItems = ArrayList<FlavorSearchMatch>()
        val subOptionsMap = LinkedHashMap<String, Set<String>>()
        var nextOrder = 0

        fun register(info: DescriptorInfo) {
            val prev = map.put(info.id, info)
            check(prev == null) { "Duplicate descriptor ID: ${info.id}" }
        }

        for (family in flavorWheelFamilies) {
            register(
                DescriptorInfo(
                    id = family.id,
                    label = family.label,
                    vocabulary = DescriptorVocabulary.FLAVOR_WHEEL,
                    colorArgb = family.colorArgb,
                    familyId = family.id,
                    order = nextOrder++,
                ),
            )
            searchItems.add(
                FlavorSearchMatch(
                    id = family.id,
                    label = family.label,
                    emoji = family.emoji,
                    familyId = family.id,
                    familyLabel = family.label,
                    subcategoryLabel = null,
                    colorArgb = family.colorArgb,
                    tier = 1,
                ),
            )
            for (sub in family.subcategories) {
                register(
                    DescriptorInfo(
                        id = sub.id,
                        label = sub.label,
                        vocabulary = DescriptorVocabulary.FLAVOR_WHEEL,
                        colorArgb = family.colorArgb,
                        familyId = family.id,
                        order = nextOrder++,
                    ),
                )
                searchItems.add(
                    FlavorSearchMatch(
                        id = sub.id,
                        label = sub.label,
                        emoji = sub.emoji,
                        familyId = family.id,
                        familyLabel = family.label,
                        subcategoryLabel = null,
                        colorArgb = family.colorArgb,
                        tier = 2,
                    ),
                )
                for (note in sub.notes) {
                    register(
                        DescriptorInfo(
                            id = note.id,
                            label = note.label,
                            vocabulary = DescriptorVocabulary.FLAVOR_WHEEL,
                            colorArgb = family.colorArgb,
                            familyId = family.id,
                            order = nextOrder++,
                        ),
                    )
                    searchItems.add(
                        FlavorSearchMatch(
                            id = note.id,
                            label = note.label,
                            emoji = null,
                            familyId = family.id,
                            familyLabel = family.label,
                            subcategoryLabel = sub.label,
                            colorArgb = family.colorArgb,
                            tier = 3,
                        ),
                    )
                }
            }
        }

        fun registerOptions(options: List<QualityOption>, vocab: DescriptorVocabulary) {
            for (opt in options) {
                register(
                    DescriptorInfo(
                        id = opt.id,
                        label = opt.label,
                        vocabulary = vocab,
                        order = nextOrder++,
                    ),
                )
                if (opt.subOptions.isNotEmpty()) {
                    subOptionsMap[opt.id] = opt.subOptions.mapTo(LinkedHashSet()) { it.id }
                    for (sub in opt.subOptions) {
                        register(
                            DescriptorInfo(
                                id = sub.id,
                                label = sub.label,
                                vocabulary = vocab,
                                parentId = opt.id,
                                order = nextOrder++,
                            ),
                        )
                    }
                }
            }
        }

        registerOptions(mouthfeelOptions, DescriptorVocabulary.MOUTHFEEL)
        registerOptions(aftertasteOptions, DescriptorVocabulary.AFTERTASTE)
        for (group in acidityGroups) {
            registerOptions(group.options, DescriptorVocabulary.ACIDITY)
        }
        registerOptions(sweetnessOptions, DescriptorVocabulary.SWEETNESS)

        byId = map
        allSearchableWheelItems = searchItems
        subOptionIdsByParent = subOptionsMap
    }

    /** All registered descriptor entries across every vocabulary, in stable lexicon order. */
    val allDescriptors: Collection<DescriptorInfo>
        get() = byId.values

    /** Which vocabulary applies to [field], or null for [RatingField.OVERALL]. */
    fun vocabularyFor(field: RatingField): DescriptorVocabulary? = when (field) {
        RatingField.DRY_AROMA,
        RatingField.AROMA,
        RatingField.FLAVOR,
        -> DescriptorVocabulary.FLAVOR_WHEEL
        RatingField.MOUTHFEEL -> DescriptorVocabulary.MOUTHFEEL
        RatingField.AFTERTASTE -> DescriptorVocabulary.AFTERTASTE
        RatingField.ACIDITY -> DescriptorVocabulary.ACIDITY
        RatingField.SWEETNESS -> DescriptorVocabulary.SWEETNESS
        RatingField.OVERALL -> null
    }

    fun supportsDescriptors(field: RatingField): Boolean = vocabularyFor(field) != null

    fun usesFlavorWheel(field: RatingField): Boolean =
        vocabularyFor(field) == DescriptorVocabulary.FLAVOR_WHEEL

    /** O(1) metadata lookup by descriptor ID; null if unknown. */
    fun descriptorById(id: String): DescriptorInfo? = byId[id]

    /** Returns true iff [id] is a valid descriptor for [field]. */
    fun isValidFor(field: RatingField, id: String): Boolean {
        val expected = vocabularyFor(field) ?: return false
        return byId[id]?.vocabulary == expected
    }

    /** Child option IDs for a parent quality chip (e.g. `mf_smooth` -> silky/velvety/syrupy/creamy). */
    fun subOptionIds(parentId: String): Set<String> = subOptionIdsByParent[parentId].orEmpty()

    /**
     * Case-insensitive substring search across all 3 tiers of the Flavour Wheel.
     * Prefix matches are listed ahead of mid-string matches, preserving lexicon order within each group.
     */
    fun searchFlavorWheel(query: String): List<FlavorSearchMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val prefix = ArrayList<FlavorSearchMatch>()
        val contains = ArrayList<FlavorSearchMatch>()
        for (item in allSearchableWheelItems) {
            if (item.label.startsWith(trimmed, ignoreCase = true)) {
                prefix.add(item)
            } else if (item.label.contains(trimmed, ignoreCase = true)) {
                contains.add(item)
            }
        }
        prefix.addAll(contains)
        return prefix
    }
}
