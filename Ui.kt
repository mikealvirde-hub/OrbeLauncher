package mx.orbe.launcher
import android.app.Dialog
import android.graphics.*
import android.graphics.drawable.*
import android.os.Build
import android.view.WindowManager

var skin = 0
val themes = arrayOf(0xF0263052.toInt() to 0xF00E1322.toInt(), 0xF01F4A45.toInt() to 0xF00A1A18.toInt(), 0xF04A2740.toInt() to 0xF01A0C17.toInt(), 0xF0222222.toInt() to 0xF0000000.toInt(), 0xF0263052.toInt() to 0xF00E1322.toInt(), 0xF0263052.toInt() to 0xF00E1322.toInt())
fun card(radius: Float, a: Int = themes[skin].first, b: Int = themes[skin].second) =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b)).apply { cornerRadius = radius; setStroke(2, 0x33FFFFFF) }

fun Dialog.glass() {
    val w = window ?: return
    val d = context.resources.displayMetrics.density
    w.setBackgroundDrawable(InsetDrawable(card(28 * d), (16 * d).toInt()))
    w.setElevation(24 * d)
    if (Build.VERSION.SDK_INT >= 31) {
        w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        w.attributes = w.attributes.apply { blurBehindRadius = 40 }
    }
}

fun aurora(): Drawable {
    if (Build.VERSION.SDK_INT < 33) return card(0f)
    val sh = RuntimeShader("uniform float2 r; half4 main(float2 p){ float2 u=p/r; float a=sin(u.x*3.+sin(u.y*4.)); float b=sin(u.y*5.+a*1.6); float3 c=mix(float3(.04,.05,.09),float3(.10,.15,.30),smoothstep(-1.,1.,b)); c+=float3(.14,.08,.22)*pow(max(0.,a*b),3.); return half4(half3(c),1.); }")
    return object : Drawable() {
        private val p = Paint()
        override fun draw(c: Canvas) { sh.setFloatUniform("r", bounds.width().toFloat(), bounds.height().toFloat()); p.shader = sh; c.drawRect(bounds, p) }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }
}
