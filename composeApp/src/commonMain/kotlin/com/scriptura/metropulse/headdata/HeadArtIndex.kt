package com.scriptura.metropulse.headdata

/* GENERATED FILE — do not edit by hand (scripts/gen_head_art_index.py).
 * A few-byte index over the multi-MB HeadData map: the key set and the
 * canvas aspect ratios (width/height) of every headstock artwork.

 * HeadImages.has()/aspect() used to touch HeadData itself during
 * composition, which force-initialized a 3.27 MB object (every base64
 * literal) ON THE UI THREAD in the tuner screen's first frame — the
 * main-thread stall behind the floating-pill-bar tab lag. This index
 * answers those calls instantly; only the background decoder reads
 * HeadData now. Values verified from the actual images (Pillow).
 */

object HeadArtIndex {
    val keys: Set<String> = setOf(
        "gibson_guitar_base",
        "gibson_guitar_0",
        "gibson_guitar_1",
        "gibson_guitar_2",
        "gibson_guitar_3",
        "gibson_guitar_4",
        "gibson_guitar_5",
        "gibson_bass_base",
        "gibson_bass_0",
        "gibson_bass_1",
        "gibson_bass_2",
        "gibson_bass_3",
        "head_acoustic",
        "head_jbass",
        "head_electric7_base",
        "head_electric7_1",
        "head_electric7_2",
        "head_electric7_3",
        "head_electric7_4",
        "head_electric7_5",
        "head_electric7_6",
        "head_electric7_7",
        "head_black12_base",
        "head_black12_1",
        "head_black12_2",
        "head_black12_3",
        "head_black12_4",
        "head_black12_5",
        "head_black12_6",
        "head_black12_7",
        "head_black12_8",
        "head_black12_9",
        "head_black12_10",
        "head_black12_11",
        "head_black12_12",
        "head_modern5_base",
        "head_modern5_1",
        "head_modern5_2",
        "head_modern5_3",
        "head_modern5_4",
        "head_modern5_5",
        "head_ukulele_base",
        "head_ukulele_1",
        "head_ukulele_2",
        "head_ukulele_3",
        "head_ukulele_4",
    )

    /* image width / height — feeds the artwork box sizing so the
     * heads layout is exact from the FIRST frame (no reflow when the
     * async decode lands). */
    val aspects: Map<String, Double> = mapOf(
        "gibson_guitar_base" to 0.5233,
        "gibson_guitar_0" to 0.5233,
        "gibson_guitar_1" to 0.5233,
        "gibson_guitar_2" to 0.5233,
        "gibson_guitar_3" to 0.5233,
        "gibson_guitar_4" to 0.5233,
        "gibson_guitar_5" to 0.5233,
        "gibson_bass_base" to 0.6247,
        "gibson_bass_0" to 0.6247,
        "gibson_bass_1" to 0.6247,
        "gibson_bass_2" to 0.6247,
        "gibson_bass_3" to 0.6247,
        "head_acoustic" to 0.5233,
        "head_jbass" to 0.6247,
        "head_electric7_base" to 0.4547,
        "head_electric7_1" to 0.4547,
        "head_electric7_2" to 0.4547,
        "head_electric7_3" to 0.4547,
        "head_electric7_4" to 0.4547,
        "head_electric7_5" to 0.4547,
        "head_electric7_6" to 0.4547,
        "head_electric7_7" to 0.4547,
        "head_black12_base" to 0.4287,
        "head_black12_1" to 0.4287,
        "head_black12_2" to 0.4287,
        "head_black12_3" to 0.4287,
        "head_black12_4" to 0.4287,
        "head_black12_5" to 0.4287,
        "head_black12_6" to 0.4287,
        "head_black12_7" to 0.4287,
        "head_black12_8" to 0.4287,
        "head_black12_9" to 0.4287,
        "head_black12_10" to 0.4287,
        "head_black12_11" to 0.4287,
        "head_black12_12" to 0.4287,
        "head_modern5_base" to 0.5387,
        "head_modern5_1" to 0.5387,
        "head_modern5_2" to 0.5387,
        "head_modern5_3" to 0.5387,
        "head_modern5_4" to 0.5387,
        "head_modern5_5" to 0.5387,
        "head_ukulele_base" to 0.5620,
        "head_ukulele_1" to 0.5620,
        "head_ukulele_2" to 0.5620,
        "head_ukulele_3" to 0.5620,
        "head_ukulele_4" to 0.5620,
    )

    /* the six BASE artworks the instrument picker renders — warmed
     * in the background when that sheet opens so the rows never
     * decode on the UI thread. */
    val baseKeys: Set<String> = setOf(
        "gibson_guitar_base",
        "gibson_bass_base",
        "head_electric7_base",
        "head_black12_base",
        "head_modern5_base",
        "head_ukulele_base",
    )
}
