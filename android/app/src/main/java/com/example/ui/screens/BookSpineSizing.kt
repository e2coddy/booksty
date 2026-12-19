package com.example.ui.screens

/** Width in dp for a crop rendered at [displayHeight] dp.
 *  Normal book spines use their decorative widths; real photos preserve their ratio.
 *  Extreme aspect ratios are bounded for usable touch targets / shelves. The image
 *  is then rendered with ContentScale.Fit, so no pixels of the crop are discarded.
 */
internal fun photoSpineWidth(
    pixelWidth:Int,
    pixelHeight:Int,
    displayHeight:Float,
    minWidth:Float=16f,
    maxWidth:Float=80f
):Float? {
    if(pixelWidth<=0 || pixelHeight<=0 || !displayHeight.isFinite() || displayHeight<=0f ||
        !minWidth.isFinite() || !maxWidth.isFinite() || minWidth<=0f || maxWidth<minWidth) return null
    return (displayHeight.toDouble()*pixelWidth/pixelHeight).toFloat().coerceIn(minWidth,maxWidth)
}
