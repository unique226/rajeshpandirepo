package com.example

import com.example.domain.model.ParsedCommand
import com.example.domain.model.PlannedSkillCategory
import com.example.domain.parser.CommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun `parses wake only phrase for default and custom name`() {
        val wakeDefault = CommandParser.parse("Hey Jarvis", "Jarvis")
        assertTrue(wakeDefault is ParsedCommand.WakeOnly)

        val wakeCustom = CommandParser.parse("Hey Friday", "Friday")
        assertTrue(wakeCustom is ParsedCommand.WakeOnly)

        assertTrue(CommandParser.containsWakePhrase("hey jarvis call dad", "Jarvis"))
        assertFalse(CommandParser.containsWakePhrase("call dad", "Jarvis"))
    }

    @Test
    fun `parses voice call command with wake phrase`() {
        val parsed = CommandParser.parse("Hey Jarvis, call Dad", "Jarvis")
        assertTrue(parsed is ParsedCommand.CallContact)
        assertEquals("Dad", (parsed as ParsedCommand.CallContact).contactQuery)
    }

    @Test
    fun `parses direct phone number dial command`() {
        val parsed = CommandParser.parse("dial 555-0192", "Jarvis")
        assertTrue(parsed is ParsedCommand.DialNumber)
        assertEquals("555-0192", (parsed as ParsedCommand.DialNumber).phoneNumber)
    }

    @Test
    fun `parses sms command without body and with explicit connector`() {
        val withoutBody = CommandParser.parse("Hey Jarvis, text Mom", "Jarvis")
        assertTrue(withoutBody is ParsedCommand.SendSms)
        val sms1 = withoutBody as ParsedCommand.SendSms
        assertEquals("Mom", sms1.recipientAndOptionalBody)
        assertNull(sms1.explicitBody)

        val withConnector = CommandParser.parse("Hey Jarvis, text Dad saying I am on my way", "Jarvis")
        assertTrue(withConnector is ParsedCommand.SendSms)
        val sms2 = withConnector as ParsedCommand.SendSms
        assertEquals("Dad", sms2.explicitRecipient)
        assertEquals("I am on my way", sms2.explicitBody)
    }

    @Test
    fun `parses confirmation and cancellation replies`() {
        val yes = CommandParser.parseConfirmation("yes confirm", "Jarvis")
        assertTrue(yes?.confirmed == true)

        val no = CommandParser.parseConfirmation("cancel", "Jarvis")
        assertTrue(no?.confirmed == false)
    }

    @Test
    fun `routes future planned skills transparently`() {
        val openApp = CommandParser.parse("Hey Jarvis, open Spotify", "Jarvis")
        assertTrue(openApp is ParsedCommand.PlannedSkillRequest)
        assertEquals(
            PlannedSkillCategory.OPEN_APP,
            (openApp as ParsedCommand.PlannedSkillRequest).category
        )
    }
}
