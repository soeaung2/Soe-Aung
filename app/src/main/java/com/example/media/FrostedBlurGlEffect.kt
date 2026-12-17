package com.example.media

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.data.BlurMaskConfig

/**
 * Custom OpenGL ES 2.0 Media3 GlEffect that renders a translucent frosted-glass blur
 * ("မှုန်မှုန်အကြည်လေး") strictly over the original burned-in subtitle region.
 */
@UnstableApi
class FrostedBlurGlEffect(
    private val blurConfig: BlurMaskConfig
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return FrostedBlurShaderProgram(useHdr, blurConfig)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !blurConfig.enabled || blurConfig.frostIntensity <= 0.01f
    }
}

@UnstableApi
private class FrostedBlurShaderProgram(
    useHdr: Boolean,
    private val blurConfig: BlurMaskConfig
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private val glProgram: GlProgram
    private var frameWidth: Int = 1080
    private var frameHeight: Int = 1920

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frameWidth = inputWidth.coerceAtLeast(1)
        frameHeight = inputHeight.coerceAtLeast(1)
        return Size(frameWidth, frameHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uTexelSize", floatArrayOf(1f / frameWidth, 1f / frameHeight))

            val halfW = (blurConfig.widthFraction / 2f).coerceIn(0.08f, 0.5f)
            val halfH = (blurConfig.heightFraction / 2f).coerceIn(0.02f, 0.25f)
            // Note: OpenGL texture Y=0 is bottom, Y=1 is top; UI Y=0 is top, Y=1 is bottom
            val glCenterY = (1f - blurConfig.verticalPositionFraction).coerceIn(halfH, 1f - halfH)

            glProgram.setFloatsUniform(
                "uBoxBounds",
                floatArrayOf(0.5f - halfW, glCenterY - halfH, 0.5f + halfW, glCenterY + halfH)
            )
            glProgram.setFloatUniform("uFrostAlpha", blurConfig.frostIntensity.coerceIn(0.05f, 0.75f))

            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform vec4 uBoxBounds; // minX, minY, maxX, maxY
            uniform float uFrostAlpha;
            varying vec2 vTexCoord;

            void main() {
                vec4 orig = texture2D(uTexSampler, vTexCoord);

                vec2 center = vec2((uBoxBounds.x + uBoxBounds.z) * 0.5, (uBoxBounds.y + uBoxBounds.w) * 0.5);
                vec2 halfSize = vec2((uBoxBounds.z - uBoxBounds.x) * 0.5, (uBoxBounds.w - uBoxBounds.y) * 0.5);
                vec2 dist = abs(vTexCoord - center) - (halfSize - vec2(0.015, 0.015));
                float sdf = length(max(dist, 0.0)) + min(max(dist.x, dist.y), 0.0) - 0.015;

                if (sdf > 0.008) {
                    gl_FragColor = orig;
                    return;
                }

                // Multi-ring frosted glass Gaussian-style blur
                vec4 acc = vec4(0.0);
                float totalW = 0.0;
                float stepPx = 4.5 + uFrostAlpha * 8.0;
                for (int x = -3; x <= 3; x++) {
                    for (int y = -3; y <= 3; y++) {
                        vec2 off = vec2(float(x), float(y)) * uTexelSize * stepPx;
                        float w = 1.0 / (1.0 + float(x * x + y * y) * 0.25);
                        acc += texture2D(uTexSampler, clamp(vTexCoord + off, 0.0, 1.0)) * w;
                        totalW += w;
                    }
                }
                vec4 blurred = acc / totalW;

                // Soft translucent frosted glass tint (not black!)
                vec3 frostColor = mix(blurred.rgb, vec3(0.92, 0.95, 1.0), 0.18 + uFrostAlpha * 0.25);
                float edgeMask = 1.0 - smoothstep(-0.004, 0.006, sdf);
                vec3 finalRgb = mix(orig.rgb, frostColor, edgeMask);
                gl_FragColor = vec4(finalRgb, orig.a);
            }
        """
    }
}
