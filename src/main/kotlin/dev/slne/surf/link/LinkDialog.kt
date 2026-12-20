package dev.slne.surf.link

import net.kyori.adventure.key.Key
import net.kyori.adventure.nbt.CompoundBinaryTag
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor.*
import net.kyori.adventure.text.format.TextDecoration.UNDERLINED
import net.minestom.server.dialog.*

private val codePattern = Regex("[0-9A-HJKMNP-TV-Za-hjkmnp-tv-z]{8}")

internal fun parseCode(input: String): String? =
    input.trim().removePrefix("/link ").trim().takeIf(codePattern::matches)?.uppercase()

internal val cancelKey = Key.key("surf:cancel")

internal fun linkDialog(name: String, website: String, submit: Key, error: String): Dialog {
    val body = buildList {
        add(DialogBody.PlainMessage(text("Angemeldet als $name", AQUA), 300))
        add(
            DialogBody.PlainMessage(
                text("Gib nur deinen eigenen Code ein. Eine bestehende Verknüpfung wird ersetzt."),
                300
            )
        )
        val link = text("Website öffnen", AQUA).decorate(UNDERLINED)
            .clickEvent(ClickEvent.openUrl(website))
        add(DialogBody.PlainMessage(link, 300))
        if (error.isNotEmpty()) add(DialogBody.PlainMessage(text(error, RED), 300))
    }
    val input = DialogInput.Text("code", 240, text("Verknüpfungscode"), true, "", 32, null)
    // The URL confirmation returns to this screen without sending a server action.
    val metadata = DialogMetadata(
        text("Account verknüpfen", GOLD), null, true, false,
        DialogAfterAction.NONE, body, listOf(input)
    )
    return Dialog.Confirmation(
        metadata,
        DialogActionButton(
            text("Verknüpfen", GREEN),
            null,
            130,
            DialogAction.DynamicCustom(submit, null)
        ),
        DialogActionButton(
            text("Abbrechen", RED),
            null,
            130,
            DialogAction.Custom(cancelKey, CompoundBinaryTag.empty())
        )
    )
}
