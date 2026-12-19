import com.example.data.model.PetCatalog
import com.example.ui.theme.PaletteTones
import kotlin.math.pow

private fun luminance(argb: Long): Double = listOf(16,8,0).zip(listOf(.2126,.7152,.0722)).sumOf { (shift, weight) ->
    val s = (argb shr shift and 255) / 255.0
    weight * if (s <= .04045) s / 12.92 else ((s + .055) / 1.055).pow(2.4)
}
private fun ratio(a: Long,b: Long): Double { val x=luminance(a); val y=luminance(b); return (maxOf(x,y)+.05)/(minOf(x,y)+.05) }
fun main() {
    var tests=0
    for (species in PetCatalog.species) for (dark in listOf(false,true)) {
        val t=PaletteTones(species.color,dark)
        val pairs = listOf(
            Triple("primary",t.primary,t.onPrimary), Triple("secondary",t.secondary,t.onPrimary), Triple("tertiary",t.tertiary,t.onPrimary),
            Triple("primaryContainer",t.primaryContainer,t.onPrimaryContainer), Triple("secondaryContainer",t.secondaryContainer,t.onSecondaryContainer), Triple("tertiaryContainer",t.tertiaryContainer,t.onSecondaryContainer),
            Triple("background",t.background,t.onSurface), Triple("surface",t.surface,t.onSurface), Triple("surfaceVariant",t.surfaceVariant,t.onSurfaceVariant),
            Triple("card",t.surfaceContainerHighest,t.onSurface), Triple("card muted",t.surfaceContainerHighest,t.onSurfaceVariant), Triple("calendar inactive",t.surface,t.onSurfaceVariant),
            Triple("link on card",t.surfaceContainerHighest,t.primary), Triple("inverse",t.inverseSurface,t.inverseOnSurface)
        )
        for ((role,bg,fg) in pairs) { val c=ratio(bg,fg); check(c>=4.5) { "${species.id} dark=$dark $role contrast=$c" }; tests++ }
        check(t.primaryContainer!=t.surface && t.primary!=t.primaryContainer && t.surfaceContainerHighest!=t.surface)
        tests++
    }
    println("$tests theme role checks passed for ${PetCatalog.species.size * 2} palettes")
}
