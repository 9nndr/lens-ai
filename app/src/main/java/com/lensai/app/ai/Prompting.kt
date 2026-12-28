package com.lensai.app.ai

object Prompting {

    /**
     * Identity preservation is the owner's first requirement, so it is written into every
     * request, not left to the free-text instruction.
     */
    private const val IDENTITY = """
Retouch this photograph. Preserve the person's identity exactly: the same face shape, the same eyes, nose and mouth, the same skin tone, the same age, the same expression, the same facial hair, the same clothing and the same background. Do not add details that were not in the original. Do not replace this photograph with a generated or different image; only improve the existing one.
"""

    private const val FINISH = """
Keep the result photorealistic and consistent with the original photograph. Avoid plastic or over-smoothed skin. Do not change the framing.
"""

    fun build(instruction: String): String {
        val asked = instruction.trim().ifBlank { "Improve the light, colour and detail naturally." }
        return IDENTITY.trim() + "\n\nRequested edit: " + asked + "\n\n" + FINISH.trim()
    }
}
