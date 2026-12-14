package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalExamHallColors

/**
 * Distinct Indian public-service & campus career archetypes, each paired with a
 * bespoke sculpted luxury emblem artwork bundled in res/drawable/.
 */
enum class ExamRoleArchetype(val label: String) {
    OFFICER("Civil Services Officer"),
    POLICE("Police & Paramilitary"),
    DEFENCE("Armed Forces"),
    ENGINEERING("Engineering & Space"),
    PSU_ENERGY("PSU & Core Energy"),
    BANKING("Banking & Finance"),
    RAILWAY("Indian Railways"),
    MEDICAL("Medical & Health"),
    ACADEMIA("University & Teaching"),
    LAW_JUDICIARY("Law & Judiciary"),
    PRIVATE_TECH("Private & Campus"),
    CENTRAL_STAFF("Central Services")
}

@Composable
fun roleAccentColor(archetype: ExamRoleArchetype): Color {
    val c = LocalExamHallColors.current
    return when (archetype) {
        ExamRoleArchetype.OFFICER -> c.highlighter
        ExamRoleArchetype.POLICE -> c.cobalt
        ExamRoleArchetype.DEFENCE -> c.verified
        ExamRoleArchetype.ENGINEERING -> c.omr
        ExamRoleArchetype.PSU_ENERGY -> c.amber
        ExamRoleArchetype.BANKING -> c.verified
        ExamRoleArchetype.RAILWAY -> c.omr
        ExamRoleArchetype.MEDICAL -> c.cobalt
        ExamRoleArchetype.ACADEMIA -> c.omr
        ExamRoleArchetype.LAW_JUDICIARY -> c.highlighter
        ExamRoleArchetype.PRIVATE_TECH -> c.iris
        ExamRoleArchetype.CENTRAL_STAFF -> c.amber
    }
}

private enum class EmblemVariant {
    UPSC_CSE_OFFICER,   // Sculpted Ashoka Lion Capital JPEG
    UPSC_NDA_CADET,     // Tri-Service Gold Aviator Wings + Anchor + Crossed Sabres
    UPSC_CDS_ACADEMY,   // Combined Officer Shield + Upright Sword + 3 Brass Pips + Laurel
    UPSC_CAPF_COMMAND,  // Crimson-Silver Paramilitary Chevron Shield + Star
    UPSC_ESE_ENGINEER,  // Precision Amber Gear + Drafting Compass + Bridge Arch
    EPFO_VAULT,         // Twin Ledger Pillars + Regulatory Balance Ring
    STATE_PSC_SUNBURST, // State Directorate Terracotta-Gold 12-Ray Sunburst + Dome
    SSC_SECRETARIAT,    // Central Secretariat Hexagon + Column + Fountain Nib
    POLICE_PATROL,      // Tactical 7-Point Star + Shield + Twin Chevrons
    ARMED_FORCES_DAGGER,// Sculpted Armed Forces Crest JPEG
    GATE_TECH_CORE,     // Sculpted Engineering Gear/Circuit JPEG
    JEE_ATOM_PRISM,     // Cobalt-Amber Orbital Atom + STEM Prism
    ISRO_DRDO_ORBIT,    // Aerospace Delta Rocket + Orbital Arc + Star
    PSU_TURBINE_FLAME,  // Copper-Gold Core Energy Turbine + Flame
    RBI_MINT_COLUMN,    // Emerald-Gold Reserve Vault Dome & Seal
    SBI_KEYHOLE_CREST,  // Sapphire-Gold Iconic Keyhole Medallion
    IBPS_PO_BANKING,    // Sculpted Banking/Finance Crest JPEG
    GRAMIN_RUPEE_GRAIN, // Mint-Gold Rural/Clerk Grain Sheaf + Rupee Coin
    RAILWAY_WHEEL,      // Crimson-Gold Spoked Locomotive Wheel + Express Tracks
    ACADEMIA_TORCH,     // Sculpted University Torch & Tome JPEG
    TEACHING_MORTAR,    // Saffron-Teal Graduation Mortarboard + Open Syllabus
    MEDICAL_CROSS,      // Cobalt-Mint Medical Cross + Caduceus Helix
    LAW_SCALES,         // Burnished Gold Scales of Justice + Pillar
    PRIVATE_TECH_CODE   // Electric Indigo Hex Terminal & Code Brackets
}

private fun resolveEmblemVariant(
    familyId: String,
    title: String,
    archetype: ExamRoleArchetype
): EmblemVariant {
    val id = familyId.lowercase().trim()
    val t = title.lowercase()

    return when {
        // ── Distinct UPSC & Central Officer Branches ──
        id == "upsc-nda" || t.contains("nda") || t.contains("national defence academy") ->
            EmblemVariant.UPSC_NDA_CADET
        id == "upsc-cds" || t.contains("cds") || t.contains("combined defence") ->
            EmblemVariant.UPSC_CDS_ACADEMY
        id == "upsc-capf" || id == "capf-paramilitary" || t.contains("capf") || t.contains("assistant commandant") ->
            EmblemVariant.UPSC_CAPF_COMMAND
        id == "upsc-ese" || t.contains("engineering services") || t.contains("ies ") || t.contains("(ese)") ->
            EmblemVariant.UPSC_ESE_ENGINEER
        id == "epfo" || t.contains("epfo") || t.contains("apfc") ->
            EmblemVariant.EPFO_VAULT
        id == "upsc-cse" || t.contains("civil services") || t.contains("ias") ->
            EmblemVariant.UPSC_CSE_OFFICER

        // ── State PSCs (distinct from UPSC CSE!) ──
        id in setOf(
            "uppsc", "mppsc", "rpsc", "gpsc", "tnpsc", "appsc", "tgpsc", "keralapsc",
            "kpsc-ka", "mpsc-mh", "opsc", "wbpsc", "ppsc", "hpsc", "hppsc", "jpsc", "ukpsc", "bpsc",
            "cgpsc", "apsc-assam", "arpsc", "goapsc", "manipur-psc", "meghalayapsc", "mzpsc", "npsc", "spsc", "tpsc"
        ) || t.contains("psc") || t.contains("pcs") ->
            EmblemVariant.STATE_PSC_SUNBURST

        // ── Engineering, Space & Entrances ──
        id == "jee-main" || t.contains("jee") ->
            EmblemVariant.JEE_ATOM_PRISM
        id in setOf("isro", "drdo", "barc-npcil") || t.contains("isro") || t.contains("drdo") || t.contains("barc") ->
            EmblemVariant.ISRO_DRDO_ORBIT
        id == "gate" || t.contains("gate") ->
            EmblemVariant.GATE_TECH_CORE

        // ── Banking & Regulatory Sub-categories ──
        id in setOf("rbi-grade-b", "rbi-assistant", "sebi-rbi-reg") ||
            t.contains("rbi") || t.contains("sebi") || t.contains("reserve bank") ->
            EmblemVariant.RBI_MINT_COLUMN
        id in setOf("sbi-po", "sbi-clerk", "sbi-so") || t.contains("sbi") || t.contains("state bank") ->
            EmblemVariant.SBI_KEYHOLE_CREST
        id in setOf("ibps-rrb", "ibps-clerk", "nabard", "lic-insurance", "bank-so-local") ||
            t.contains("gramin") || t.contains("rrb po") || t.contains("rrb clerk") || t.contains("nabard") || t.contains("lic") ->
            EmblemVariant.GRAMIN_RUPEE_GRAIN
        id in setOf("ibps-po", "ibps-so", "private-banks") || t.contains("ibps") ->
            EmblemVariant.IBPS_PO_BANKING

        // ── SSC, Police & Defence ──
        id in setOf("ssc-cpo", "ssc-gd", "up-police", "tnusrb", "wbprb", "rpf") ||
            t.contains("police") || t.contains("constable") || t.contains("cpo") || t.contains("rpf") ->
            EmblemVariant.POLICE_PATROL
        id.startsWith("ssc-") || id in setOf("india-post-gds", "fci", "upsssc") ->
            EmblemVariant.SSC_SECRETARIAT
        id in setOf("afcat", "coast-guard", "agniveer-army", "agniveer-navy", "agniveer-airforce") ->
            EmblemVariant.ARMED_FORCES_DAGGER

        // ── Railways, Energy, Teaching, Medical, Law, Tech ──
        id in setOf("rrb-ntpc", "rrb-group-d", "rrb-alp", "rrb-je", "metro-rail") ||
            t.contains("railway") || t.contains("loco") || t.contains("metro") ->
            EmblemVariant.RAILWAY_WHEEL
        id in setOf("ctet", "state-tet", "kvs-nvs-emrs", "cuet-ug", "cuet-pg") ||
            t.contains("ctet") || t.contains("tet") || t.contains("kvs") || t.contains("cuet") ->
            EmblemVariant.TEACHING_MORTAR
        id in setOf("ugc-net", "csir-net", "iit-nit-faculty") || t.contains("net") ->
            EmblemVariant.ACADEMIA_TORCH

        // ── Fallback by Archetype ──
        else -> when (archetype) {
            ExamRoleArchetype.OFFICER -> EmblemVariant.UPSC_CSE_OFFICER
            ExamRoleArchetype.CENTRAL_STAFF -> EmblemVariant.SSC_SECRETARIAT
            ExamRoleArchetype.LAW_JUDICIARY -> EmblemVariant.LAW_SCALES
            ExamRoleArchetype.POLICE -> EmblemVariant.POLICE_PATROL
            ExamRoleArchetype.DEFENCE -> EmblemVariant.ARMED_FORCES_DAGGER
            ExamRoleArchetype.ENGINEERING -> EmblemVariant.GATE_TECH_CORE
            ExamRoleArchetype.PSU_ENERGY -> EmblemVariant.PSU_TURBINE_FLAME
            ExamRoleArchetype.PRIVATE_TECH -> EmblemVariant.PRIVATE_TECH_CODE
            ExamRoleArchetype.BANKING -> EmblemVariant.IBPS_PO_BANKING
            ExamRoleArchetype.RAILWAY -> EmblemVariant.RAILWAY_WHEEL
            ExamRoleArchetype.ACADEMIA -> EmblemVariant.ACADEMIA_TORCH
            ExamRoleArchetype.MEDICAL -> EmblemVariant.MEDICAL_CROSS
        }
    }
}

@DrawableRes
private fun drawableForVariant(variant: EmblemVariant): Int? = when (variant) {
    EmblemVariant.UPSC_CSE_OFFICER -> R.drawable.img_emblem_officer_1797159399128
    EmblemVariant.ARMED_FORCES_DAGGER -> R.drawable.img_emblem_defence_1797159395961
    EmblemVariant.GATE_TECH_CORE -> R.drawable.img_emblem_engineering_1797159397868
    EmblemVariant.IBPS_PO_BANKING -> R.drawable.img_emblem_banking_1797159400370
    EmblemVariant.ACADEMIA_TORCH -> R.drawable.img_emblem_academia_1797159399633
    else -> null
}

/**
 * Framed editorial medallion badge displaying distinct, sub-category-aware emblem artwork
 * with crisp Exam Hall border & cohesive obsidian backdrop.
 */
@Composable
fun RoleEmblemBadge(
    archetype: ExamRoleArchetype,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    familyId: String = "",
    title: String = ""
) {
    val colors = LocalExamHallColors.current
    val shape = RoundedCornerShape(14.dp)
    val variant = resolveEmblemVariant(familyId = familyId, title = title, archetype = archetype)
    val drawableRes = drawableForVariant(variant)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "${archetype.label} emblem" }
            .clip(shape)
            .background(Color(0xFF10131C))
            .border(1.dp, colors.ruleStrong, shape)
    ) {
        if (drawableRes != null) {
            val imageScale = when (drawableRes) {
                R.drawable.img_emblem_banking_1797159400370 -> 1.24f
                R.drawable.img_emblem_academia_1797159399633 -> 1.18f
                else -> 1.08f
            }
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = archetype.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(imageScale)
            )
        } else {
            SubCategoryEmblemCanvas(variant = variant, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SubCategoryEmblemCanvas(
    variant: EmblemVariant,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val strokeW = (w * 0.044f).coerceAtLeast(1.3f)
        val fineW = (w * 0.028f).coerceAtLeast(1.0f)
        val roundStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val fineStroke = Stroke(width = fineW, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val bgGlow: Color
        val primary: Color
        val secondary: Color
        when (variant) {
            EmblemVariant.UPSC_NDA_CADET -> {
                bgGlow = Color(0xFF1D3B68); primary = Color(0xFFF3C969); secondary = Color(0xFF7EC8FF)
            }
            EmblemVariant.UPSC_CDS_ACADEMY -> {
                bgGlow = Color(0xFF1A3A2C); primary = Color(0xFFE7C266); secondary = Color(0xFF72E09C)
            }
            EmblemVariant.UPSC_CAPF_COMMAND -> {
                bgGlow = Color(0xFF4B1822); primary = Color(0xFFE6ECF5); secondary = Color(0xFFFF5C6C)
            }
            EmblemVariant.UPSC_ESE_ENGINEER -> {
                bgGlow = Color(0xFF3E2D12); primary = Color(0xFFF6B94E); secondary = Color(0xFFFDE6A8)
            }
            EmblemVariant.EPFO_VAULT -> {
                bgGlow = Color(0xFF133A3F); primary = Color(0xFF5EEAD4); secondary = Color(0xFFF3C969)
            }
            EmblemVariant.STATE_PSC_SUNBURST -> {
                bgGlow = Color(0xFF412318); primary = Color(0xFFF4B860); secondary = Color(0xFFFF8F6B)
            }
            EmblemVariant.SSC_SECRETARIAT -> {
                bgGlow = Color(0xFF282D42); primary = Color(0xFFE6C57A); secondary = Color(0xFFA9B7D9)
            }
            EmblemVariant.POLICE_PATROL -> {
                bgGlow = Color(0xFF1A2A4A); primary = Color(0xFFE2E8F0); secondary = Color(0xFF60A5FA)
            }
            EmblemVariant.JEE_ATOM_PRISM -> {
                bgGlow = Color(0xFF172F54); primary = Color(0xFF60A5FA); secondary = Color(0xFFFBBF24)
            }
            EmblemVariant.ISRO_DRDO_ORBIT -> {
                bgGlow = Color(0xFF2A2246); primary = Color(0xFFFF964F); secondary = Color(0xFF7DD3FC)
            }
            EmblemVariant.PSU_TURBINE_FLAME -> {
                bgGlow = Color(0xFF3E2414); primary = Color(0xFFFB923C); secondary = Color(0xFFFDE047)
            }
            EmblemVariant.RBI_MINT_COLUMN -> {
                bgGlow = Color(0xFF11392B); primary = Color(0xFFE9C46A); secondary = Color(0xFF5EEAD4)
            }
            EmblemVariant.SBI_KEYHOLE_CREST -> {
                bgGlow = Color(0xFF0E2C4D); primary = Color(0xFF38BDF8); secondary = Color(0xFFF3C969)
            }
            EmblemVariant.GRAMIN_RUPEE_GRAIN -> {
                bgGlow = Color(0xFF183824); primary = Color(0xFF86EFAC); secondary = Color(0xFFFACC15)
            }
            EmblemVariant.RAILWAY_WHEEL -> {
                bgGlow = Color(0xFF471A21); primary = Color(0xFFF3C969); secondary = Color(0xFFFF707D)
            }
            EmblemVariant.TEACHING_MORTAR -> {
                bgGlow = Color(0xFF292647); primary = Color(0xFFFBBF24); secondary = Color(0xFF5EEAD4)
            }
            EmblemVariant.MEDICAL_CROSS -> {
                bgGlow = Color(0xFF143547); primary = Color(0xFF67E8F9); secondary = Color(0xFFFB7185)
            }
            EmblemVariant.LAW_SCALES -> {
                bgGlow = Color(0xFF382917); primary = Color(0xFFF3C969); secondary = Color(0xFFCBD5E1)
            }
            EmblemVariant.PRIVATE_TECH_CODE -> {
                bgGlow = Color(0xFF231F4B); primary = Color(0xFFA78BFA); secondary = Color(0xFF38BDF8)
            }
            else -> {
                bgGlow = Color(0xFF23293A); primary = Color(0xFFF3C969); secondary = Color(0xFFCBD5E1)
            }
        }

        // Subtle radial medallion depth + sculpted inner seal ring
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(bgGlow, Color(0xFF0B0E16)),
                center = Offset(cx, cy),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = primary.copy(alpha = 0.28f),
            radius = w * 0.40f,
            center = Offset(cx, cy),
            style = Stroke(width = (w * 0.018f).coerceAtLeast(0.8f))
        )

        when (variant) {
            EmblemVariant.UPSC_NDA_CADET -> {
                // Twin aviator wings + crossed cadet sabres + anchor center ring
                val wings = Path().apply {
                    moveTo(w * 0.14f, h * 0.40f)
                    lineTo(w * 0.36f, h * 0.44f)
                    lineTo(w * 0.22f, h * 0.50f)
                    lineTo(w * 0.39f, h * 0.52f)
                    moveTo(w * 0.86f, h * 0.40f)
                    lineTo(w * 0.64f, h * 0.44f)
                    lineTo(w * 0.78f, h * 0.50f)
                    lineTo(w * 0.61f, h * 0.52f)
                }
                drawPath(wings, primary, style = roundStroke)
                // Crossed swords
                drawLine(secondary, Offset(w * 0.30f, h * 0.74f), Offset(w * 0.70f, h * 0.24f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.70f, h * 0.74f), Offset(w * 0.30f, h * 0.24f), strokeW, StrokeCap.Round)
                // Central maritime anchor ring & fluke
                drawCircle(primary, radius = w * 0.08f, center = Offset(cx, h * 0.36f), style = fineStroke)
                drawLine(primary, Offset(cx, h * 0.44f), Offset(cx, h * 0.76f), strokeW, StrokeCap.Round)
                drawArc(
                    color = primary,
                    startAngle = 25f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(w * 0.33f, h * 0.52f),
                    size = androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.24f),
                    style = roundStroke
                )
            }

            EmblemVariant.UPSC_CDS_ACADEMY -> {
                // Officer academy shield + upright blade + 3 brass officer pips
                val shield = Path().apply {
                    moveTo(cx, h * 0.18f)
                    lineTo(w * 0.76f, h * 0.28f)
                    lineTo(w * 0.72f, h * 0.58f)
                    cubicTo(w * 0.68f, h * 0.72f, cx, h * 0.82f, cx, h * 0.84f)
                    cubicTo(cx, h * 0.82f, w * 0.32f, h * 0.72f, w * 0.28f, h * 0.58f)
                    lineTo(w * 0.24f, h * 0.28f)
                    close()
                }
                drawPath(shield, primary.copy(alpha = 0.14f))
                drawPath(shield, primary, style = roundStroke)
                // Upright sword & crossguard
                drawLine(secondary, Offset(cx, h * 0.26f), Offset(cx, h * 0.73f), strokeW, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.39f, h * 0.62f), Offset(w * 0.61f, h * 0.62f), strokeW, StrokeCap.Round)
                // 3 officer rank pips
                drawCircle(primary, radius = w * 0.042f, center = Offset(cx, h * 0.34f))
                drawCircle(primary, radius = w * 0.042f, center = Offset(w * 0.38f, h * 0.45f))
                drawCircle(primary, radius = w * 0.042f, center = Offset(w * 0.62f, h * 0.45f))
            }

            EmblemVariant.UPSC_CAPF_COMMAND -> {
                // 5-sided tactical command shield + bold double chevron + Ashoka star dot
                val shield = Path().apply {
                    moveTo(w * 0.24f, h * 0.22f)
                    lineTo(w * 0.76f, h * 0.22f)
                    lineTo(w * 0.76f, h * 0.56f)
                    lineTo(cx, h * 0.82f)
                    lineTo(w * 0.24f, h * 0.56f)
                    close()
                }
                drawPath(shield, secondary.copy(alpha = 0.18f))
                drawPath(shield, primary, style = roundStroke)
                // Bold tactical chevrons
                val chev1 = Path().apply {
                    moveTo(w * 0.34f, h * 0.44f); lineTo(cx, h * 0.34f); lineTo(w * 0.66f, h * 0.44f)
                }
                val chev2 = Path().apply {
                    moveTo(w * 0.34f, h * 0.58f); lineTo(cx, h * 0.48f); lineTo(w * 0.66f, h * 0.58f)
                }
                drawPath(chev1, secondary, style = roundStroke)
                drawPath(chev2, primary, style = roundStroke)
                drawCircle(secondary, radius = w * 0.048f, center = Offset(cx, h * 0.67f))
            }

            EmblemVariant.UPSC_ESE_ENGINEER -> {
                // 8-tooth precision gear framing an engineering drafting compass
                drawCircle(primary, radius = w * 0.26f, center = Offset(cx, cy), style = roundStroke)
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4.0)
                    val x1 = cx + (w * 0.25f * kotlin.math.cos(angle)).toFloat()
                    val y1 = cy + (h * 0.25f * kotlin.math.sin(angle)).toFloat()
                    val x2 = cx + (w * 0.36f * kotlin.math.cos(angle)).toFloat()
                    val y2 = cy + (h * 0.36f * kotlin.math.sin(angle)).toFloat()
                    drawLine(primary, Offset(x1, y1), Offset(x2, y2), strokeW * 1.15f, StrokeCap.Round)
                }
                // Drafting compass inside gear
                val compass = Path().apply {
                    moveTo(w * 0.36f, h * 0.66f); lineTo(cx, h * 0.29f); lineTo(w * 0.64f, h * 0.66f)
                }
                drawPath(compass, secondary, style = fineStroke)
                drawCircle(secondary, radius = w * 0.045f, center = Offset(cx, h * 0.29f))
                drawLine(secondary, Offset(w * 0.39f, h * 0.53f), Offset(w * 0.61f, h * 0.53f), fineW, StrokeCap.Round)
            }

            EmblemVariant.EPFO_VAULT -> {
                // Twin pillars + roof pediment + balance ring
                drawLine(secondary, Offset(w * 0.24f, h * 0.32f), Offset(w * 0.76f, h * 0.32f), strokeW, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.32f, h * 0.36f), Offset(w * 0.32f, h * 0.70f), strokeW, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.68f, h * 0.36f), Offset(w * 0.68f, h * 0.70f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.22f, h * 0.73f), Offset(w * 0.78f, h * 0.73f), strokeW, StrokeCap.Round)
                drawCircle(primary, radius = w * 0.11f, center = Offset(cx, h * 0.53f), style = fineStroke)
                drawCircle(secondary, radius = w * 0.045f, center = Offset(cx, h * 0.24f))
            }

            EmblemVariant.STATE_PSC_SUNBURST -> {
                // 12-ray state crest sunburst + classical arch dome
                for (i in 0 until 12) {
                    val angle = i * (Math.PI / 6.0)
                    val x1 = cx + (w * 0.22f * kotlin.math.cos(angle)).toFloat()
                    val y1 = h * 0.45f + (h * 0.22f * kotlin.math.sin(angle)).toFloat()
                    val x2 = cx + (w * 0.34f * kotlin.math.cos(angle)).toFloat()
                    val y2 = h * 0.45f + (h * 0.34f * kotlin.math.sin(angle)).toFloat()
                    drawLine(secondary.copy(alpha = 0.85f), Offset(x1, y1), Offset(x2, y2), fineW, StrokeCap.Round)
                }
                drawCircle(primary.copy(alpha = 0.22f), radius = w * 0.18f, center = Offset(cx, h * 0.45f))
                drawCircle(primary, radius = w * 0.18f, center = Offset(cx, h * 0.45f), style = roundStroke)
                drawLine(primary, Offset(w * 0.26f, h * 0.76f), Offset(w * 0.74f, h * 0.76f), strokeW, StrokeCap.Round)
            }

            EmblemVariant.SSC_SECRETARIAT -> {
                // Hexagonal secretariat seal + fountain nib center
                val hex = Path().apply {
                    for (i in 0 until 6) {
                        val angle = Math.toRadians(60.0 * i - 90.0)
                        val px = cx + (w * 0.34f * kotlin.math.cos(angle)).toFloat()
                        val py = cy + (h * 0.34f * kotlin.math.sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(hex, primary.copy(alpha = 0.12f))
                drawPath(hex, primary, style = roundStroke)
                // Fountain pen nib
                val nib = Path().apply {
                    moveTo(cx, h * 0.27f)
                    lineTo(w * 0.62f, h * 0.56f)
                    lineTo(w * 0.56f, h * 0.70f)
                    lineTo(w * 0.44f, h * 0.70f)
                    lineTo(w * 0.38f, h * 0.56f)
                    close()
                }
                drawPath(nib, secondary, style = fineStroke)
                drawLine(secondary, Offset(cx, h * 0.29f), Offset(cx, h * 0.53f), fineW, StrokeCap.Round)
                drawCircle(primary, radius = w * 0.036f, center = Offset(cx, h * 0.54f))
            }

            EmblemVariant.POLICE_PATROL -> {
                // 7-point police star inside patrol ring
                val star = Path().apply {
                    for (i in 0 until 14) {
                        val r = if (i % 2 == 0) w * 0.33f else w * 0.15f
                        val angle = Math.toRadians((i * 360.0 / 14.0) - 90.0)
                        val px = cx + (r * kotlin.math.cos(angle)).toFloat()
                        val py = cy + (r * kotlin.math.sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(star, secondary.copy(alpha = 0.22f))
                drawPath(star, primary, style = fineStroke)
                drawCircle(secondary, radius = w * 0.09f, center = Offset(cx, cy), style = fineStroke)
            }

            EmblemVariant.JEE_ATOM_PRISM -> {
                // STEM Prism triangle + glowing electron ring
                val prism = Path().apply {
                    moveTo(cx, h * 0.20f)
                    lineTo(w * 0.76f, h * 0.72f)
                    lineTo(w * 0.24f, h * 0.72f)
                    close()
                }
                drawPath(prism, primary.copy(alpha = 0.18f))
                drawPath(prism, primary, style = roundStroke)
                drawOval(
                    color = secondary,
                    topLeft = Offset(w * 0.18f, h * 0.39f),
                    size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.24f),
                    style = fineStroke
                )
                drawCircle(secondary, radius = w * 0.055f, center = Offset(cx, h * 0.51f))
            }

            EmblemVariant.ISRO_DRDO_ORBIT -> {
                // Delta aerospace rocket + orbital sweep arc + star
                drawArc(
                    color = secondary,
                    startAngle = 155f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(w * 0.16f, h * 0.36f),
                    size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.36f),
                    style = fineStroke
                )
                val rocket = Path().apply {
                    moveTo(cx, h * 0.18f)
                    lineTo(w * 0.60f, h * 0.56f)
                    lineTo(cx, h * 0.49f)
                    lineTo(w * 0.40f, h * 0.56f)
                    close()
                }
                drawPath(rocket, primary)
                drawLine(secondary, Offset(cx, h * 0.56f), Offset(cx, h * 0.80f), strokeW, StrokeCap.Round)
                drawCircle(secondary, radius = w * 0.04f, center = Offset(w * 0.74f, h * 0.28f))
            }

            EmblemVariant.PSU_TURBINE_FLAME -> {
                // Industrial hexagon + core energy flame droplet
                drawCircle(primary, radius = w * 0.32f, center = Offset(cx, cy), style = roundStroke)
                val flame = Path().apply {
                    moveTo(cx, h * 0.24f)
                    cubicTo(w * 0.72f, h * 0.44f, w * 0.68f, h * 0.74f, cx, h * 0.76f)
                    cubicTo(w * 0.32f, h * 0.74f, w * 0.28f, h * 0.44f, cx, h * 0.24f)
                    close()
                }
                drawPath(flame, secondary.copy(alpha = 0.25f))
                drawPath(flame, secondary, style = fineStroke)
            }

            EmblemVariant.RBI_MINT_COLUMN -> {
                // Double seal ring + classical central bank dome & 3 columns
                drawCircle(primary, radius = w * 0.34f, center = Offset(cx, cy), style = fineStroke)
                drawArc(
                    color = primary,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.32f, h * 0.27f),
                    size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.24f),
                    style = roundStroke
                )
                drawLine(secondary, Offset(w * 0.36f, h * 0.43f), Offset(w * 0.36f, h * 0.67f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(cx, h * 0.43f), Offset(cx, h * 0.67f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.64f, h * 0.43f), Offset(w * 0.64f, h * 0.67f), strokeW, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.28f, h * 0.70f), Offset(w * 0.72f, h * 0.70f), strokeW, StrokeCap.Round)
            }

            EmblemVariant.SBI_KEYHOLE_CREST -> {
                // Luminous sapphire circle + white-dark keyhole cutout + gold bezel
                drawCircle(primary.copy(alpha = 0.25f), radius = w * 0.34f, center = Offset(cx, cy))
                drawCircle(primary, radius = w * 0.32f, center = Offset(cx, cy), style = roundStroke)
                drawCircle(secondary, radius = w * 0.085f, center = Offset(cx, h * 0.45f))
                drawLine(secondary, Offset(cx, h * 0.50f), Offset(cx, h * 0.80f), strokeW * 1.4f, StrokeCap.Butt)
            }

            EmblemVariant.GRAMIN_RUPEE_GRAIN -> {
                // Mint-Gold Rupee monogram inside coin seal
                drawCircle(primary.copy(alpha = 0.14f), radius = w * 0.32f, center = Offset(cx, cy))
                drawCircle(primary, radius = w * 0.32f, center = Offset(cx, cy), style = roundStroke)
                drawLine(secondary, Offset(w * 0.36f, h * 0.33f), Offset(w * 0.64f, h * 0.33f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.36f, h * 0.45f), Offset(w * 0.64f, h * 0.45f), strokeW, StrokeCap.Round)
                drawArc(
                    color = secondary,
                    startAngle = -85f,
                    sweepAngle = 175f,
                    useCenter = false,
                    topLeft = Offset(w * 0.36f, h * 0.33f),
                    size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.24f),
                    style = roundStroke
                )
                drawLine(secondary, Offset(w * 0.38f, h * 0.56f), Offset(w * 0.59f, h * 0.73f), strokeW, StrokeCap.Round)
            }

            EmblemVariant.RAILWAY_WHEEL -> {
                // Spoked locomotive wheel + twin express tracks
                drawCircle(primary, radius = w * 0.28f, center = Offset(cx, h * 0.45f), style = roundStroke)
                drawCircle(secondary, radius = w * 0.07f, center = Offset(cx, h * 0.45f))
                for (i in 0 until 6) {
                    val angle = Math.toRadians(60.0 * i)
                    val x2 = cx + (w * 0.26f * kotlin.math.cos(angle)).toFloat()
                    val y2 = h * 0.45f + (h * 0.26f * kotlin.math.sin(angle)).toFloat()
                    drawLine(primary.copy(alpha = 0.85f), Offset(cx, h * 0.45f), Offset(x2, y2), fineW, StrokeCap.Round)
                }
                drawLine(secondary, Offset(w * 0.20f, h * 0.78f), Offset(w * 0.80f, h * 0.78f), strokeW, StrokeCap.Round)
            }

            EmblemVariant.TEACHING_MORTAR -> {
                // Graduation mortarboard + open syllabus folio
                val cap = Path().apply {
                    moveTo(cx, h * 0.23f)
                    lineTo(w * 0.82f, h * 0.41f)
                    lineTo(cx, h * 0.57f)
                    lineTo(w * 0.18f, h * 0.41f)
                    close()
                }
                drawPath(cap, primary.copy(alpha = 0.22f))
                drawPath(cap, primary, style = roundStroke)
                drawLine(secondary, Offset(w * 0.77f, h * 0.44f), Offset(w * 0.77f, h * 0.68f), fineW, StrokeCap.Round)
                drawArc(
                    color = secondary,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(w * 0.30f, h * 0.50f),
                    size = androidx.compose.ui.geometry.Size(w * 0.40f, h * 0.25f),
                    style = roundStroke
                )
            }

            EmblemVariant.MEDICAL_CROSS -> {
                // Clean medical cross + inner heart-pulse beat
                drawLine(primary, Offset(cx, h * 0.22f), Offset(cx, h * 0.78f), strokeW * 1.6f, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.22f, cy), Offset(w * 0.78f, cy), strokeW * 1.6f, StrokeCap.Round)
                drawCircle(secondary, radius = w * 0.085f, center = Offset(cx, cy))
            }

            EmblemVariant.LAW_SCALES -> {
                // Scales of justice
                drawLine(primary, Offset(cx, h * 0.22f), Offset(cx, h * 0.74f), strokeW, StrokeCap.Round)
                drawLine(primary, Offset(w * 0.33f, h * 0.76f), Offset(w * 0.67f, h * 0.76f), strokeW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.22f, h * 0.34f), Offset(w * 0.78f, h * 0.34f), strokeW, StrokeCap.Round)
                drawArc(
                    color = primary,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.16f, h * 0.46f),
                    size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.16f),
                    style = fineStroke
                )
                drawArc(
                    color = primary,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.62f, h * 0.46f),
                    size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.16f),
                    style = fineStroke
                )
                drawLine(secondary, Offset(w * 0.27f, h * 0.35f), Offset(w * 0.18f, h * 0.54f), fineW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.27f, h * 0.35f), Offset(w * 0.36f, h * 0.54f), fineW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.73f, h * 0.35f), Offset(w * 0.64f, h * 0.54f), fineW, StrokeCap.Round)
                drawLine(secondary, Offset(w * 0.73f, h * 0.35f), Offset(w * 0.82f, h * 0.54f), fineW, StrokeCap.Round)
            }

            EmblemVariant.PRIVATE_TECH_CODE -> {
                // Terminal code brackets < / >
                val leftChevron = Path().apply {
                    moveTo(w * 0.38f, h * 0.36f); lineTo(w * 0.23f, cy); lineTo(w * 0.38f, h * 0.64f)
                }
                val rightChevron = Path().apply {
                    moveTo(w * 0.62f, h * 0.36f); lineTo(w * 0.77f, cy); lineTo(w * 0.62f, h * 0.64f)
                }
                drawPath(leftChevron, primary, style = roundStroke)
                drawPath(rightChevron, primary, style = roundStroke)
                drawLine(secondary, Offset(w * 0.55f, h * 0.32f), Offset(w * 0.45f, h * 0.68f), strokeW, StrokeCap.Round)
            }

            else -> Unit
        }
    }
}

/**
 * Minimalist geometric Eligibility Seal glyph - crisp octagonal verification badge + check mark.
 */
@Composable
fun EligibilityGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.55.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val badge = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.22f)
            lineTo(w * 0.82f, h * 0.60f)
            cubicTo(w * 0.78f, h * 0.78f, w * 0.64f, h * 0.88f, w * 0.50f, h * 0.94f)
            cubicTo(w * 0.36f, h * 0.88f, w * 0.22f, h * 0.78f, w * 0.18f, h * 0.60f)
            lineTo(w * 0.14f, h * 0.22f)
            close()
        }
        drawPath(badge, tint, style = stroke)
        val tick = Path().apply {
            moveTo(w * 0.34f, h * 0.52f)
            lineTo(w * 0.46f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.38f)
        }
        drawPath(tick, tint, style = stroke)
    }
}

/**
 * Minimalist geometric Syllabus Folio glyph - crisp twin-page syllabus binder.
 */
@Composable
fun SyllabusGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.45.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val folio = Path().apply {
            moveTo(w * 0.50f, h * 0.24f)
            quadraticTo(w * 0.30f, h * 0.14f, w * 0.10f, h * 0.20f)
            lineTo(w * 0.10f, h * 0.80f)
            quadraticTo(w * 0.30f, h * 0.74f, w * 0.50f, h * 0.84f)
            quadraticTo(w * 0.70f, h * 0.74f, w * 0.90f, h * 0.80f)
            lineTo(w * 0.90f, h * 0.20f)
            quadraticTo(w * 0.70f, h * 0.14f, w * 0.50f, h * 0.24f)
        }
        drawPath(folio, tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.50f, h * 0.84f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, h * 0.40f), Offset(w * 0.39f, h * 0.42f), sw * 0.85f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, h * 0.56f), Offset(w * 0.39f, h * 0.58f), sw * 0.85f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.61f, h * 0.42f), Offset(w * 0.78f, h * 0.40f), sw * 0.85f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.61f, h * 0.58f), Offset(w * 0.78f, h * 0.56f), sw * 0.85f, StrokeCap.Round)
    }
}
