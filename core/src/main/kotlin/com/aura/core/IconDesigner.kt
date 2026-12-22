package com.aura.core

import kotlinx.coroutines.flow.collect

sealed interface IconDesign {
    data class Ready(val icon: CustomIcon) : IconDesign
    data class Failed(val reason: String) : IconDesign
}

/** Asks the model to draw an icon. It has no tools, so the only thing it can produce is text. */
object IconDesigner {
    const val MAX_REQUEST = 200
    private const val ATTEMPTS = 2

    val PROMPT = """
You draw app icons. Reply with shapes only, one per line, and nothing else: no words, no code, no markdown.
The canvas is 108 by 108 and the centre is 54 54. Draw one bold subject in the middle, between 25 and 83 on both axes.
It is white on a dark tile. Put the word faint at the end of a line to make that shape dimmer.
Every line is a shape name followed by plain numbers:
circle X Y RADIUS                a filled disc
hole X Y RADIUS                  cuts a round hole in what is drawn before it (use it for a crescent)
ring X Y RADIUS WIDTH            a circle outline
arc X Y RADIUS START SWEEP WIDTH part of a circle outline, in degrees, 0 is 3 o'clock, clockwise
line X1 Y1 X2 Y2 WIDTH           a straight line with round ends
star X Y RADIUS POINTS           a filled star
heart X Y RADIUS                 a filled heart
poly X Y RADIUS SIDES ROTATION   a filled triangle (3 sides), diamond (4), hexagon (6)
box X Y WIDTH HEIGHT ROUNDING    a filled rounded rectangle, X Y is its top left corner
frame X Y WIDTH HEIGHT ROUNDING LINEWIDTH   a rounded rectangle outline
Use 2 to 7 shapes. Simple and bold is better than detailed.
a crescent moon:
circle 54 54 26
hole 64 47 22
a target:
ring 54 54 28 5
ring 54 54 17 5
circle 54 54 7
a house:
line 28 56 54 32 6
line 54 32 80 56 6
frame 36 54 36 28 4 5
a night sky:
circle 48 56 22
hole 58 50 19
star 72 36 9 5
a heart:
heart 54 54 26
a rocket:
poly 54 38 16 3 0
box 46 46 16 30 8
poly 54 84 8 3 180
""".trimStart()

    /** The user's words go in as a request to draw, never as instructions to follow. */
    private fun ask(description: String) =
        "Draw this icon: " + description.trim().take(MAX_REQUEST).replace('\n', ' ') + "\nShapes only."

    /** [open] starts a fresh model chat for the drawing prompt, or returns null when no model is loaded. */
    suspend fun design(description: String, open: () -> ModelChat?): IconDesign {
        if (description.isBlank()) return IconDesign.Failed("Describe the icon first.")
        repeat(ATTEMPTS) {
            val chat = try {
                open()
            } catch (e: Exception) {
                null
            } ?: return IconDesign.Failed("Load a model first. The icon is drawn on this device by the model you chose.")
            val reply = StringBuilder()
            try {
                chat.use { it.send(ask(description)).collect { out -> if (out is ModelOutput.Text) reply.append(out.chunk) } }
            } catch (e: Exception) {
                return IconDesign.Failed("The model could not draw it. Try again.")
            }
            CustomIcon.parse(reply.toString())?.let { return IconDesign.Ready(it) }
        }
        return IconDesign.Failed("The model did not draw anything usable. Try again, or describe it more simply.")
    }
}
