package cuspymd.mcp.mod.command;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CommandExecutorMessageFilterTest {

    @Test
    public void playerChatNoiseIsExcludedFromOutcomeCandidates() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "we successfully finished our base",
                100L,
                ChatMessageCapture.MessageSource.PLAYER_CHAT
            ),
            new ChatMessageCapture.CapturedMessage(
                "Successfully filled 4 block(s)",
                120L,
                ChatMessageCapture.MessageSource.SYSTEM
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("fill 0 0 0 1 1 1 stone", messages);

        assertEquals(List.of("Successfully filled 4 block(s)"), filtered);
    }

    @Test
    public void mismatchedSuccessMarkerIsDropped() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "Set the weather to clear",
                100L,
                ChatMessageCapture.MessageSource.SYSTEM
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("time set 1000", messages);

        assertEquals(List.of(), filtered);
    }

    @Test
    public void nonPlayerMessagesAreUsedAsFallbackWhenNoKnownMarkersExist() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "Server notice: area protected",
                100L,
                ChatMessageCapture.MessageSource.SYSTEM
            ),
            new ChatMessageCapture.CapturedMessage(
                "<Player> cannot believe this",
                120L,
                ChatMessageCapture.MessageSource.PLAYER_CHAT
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("clone 0 0 0 1 1 1 2 2 2", messages);

        assertEquals(List.of("Server notice: area protected"), filtered);
    }

    @Test
    public void chatOutputCommandDoesNotTreatMessageBodyAsOutcomeSignal() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "[Player285] successfully cannot",
                100L,
                ChatMessageCapture.MessageSource.SYSTEM
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("say successfully cannot", messages);

        assertEquals(List.of(), filtered);
    }

    @Test
    public void chatOutputCommandStillKeepsExplicitParseError() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "Expected whitespace to end one argument, but found trailing data",
                100L,
                ChatMessageCapture.MessageSource.SYSTEM
            ),
            new ChatMessageCapture.CapturedMessage(
                "say test extra<--[HERE]",
                120L,
                ChatMessageCapture.MessageSource.SYSTEM
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("say test", messages);

        assertEquals(
            List.of(
                "Expected whitespace to end one argument, but found trailing data",
                "say test extra<--[HERE]"
            ),
            filtered
        );
    }

    // Issue #18: the time-marker message must be picked as feedback for "time set day".
    @Test
    public void timeMarkerMessageIsSelectedForTimeCommand() {
        String message = "Set minecraft:overworld to time marker minecraft:day";
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(message, 100L, ChatMessageCapture.MessageSource.SYSTEM)
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("time set day", messages);

        assertEquals(List.of(message), filtered);
        assertEquals("applied", CommandOutcomeAnalyzer.analyze(true, filtered, "fallback").status());
    }

    @Test
    public void timeTicksMessageIsSelectedForTimeCommand() {
        String message = "Set minecraft:overworld to 1000 tick(s)";
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(message, 100L, ChatMessageCapture.MessageSource.SYSTEM)
        );

        assertEquals(List.of(message), CommandExecutor.selectMessagesForOutcome("time set 1000", messages));
    }

    @Test
    public void gamemodeEffectAndEnchantMessagesAreSelectedForTheirCommands() {
        assertSelected("gamemode creative", "Set own game mode to Creative Mode");
        assertSelected("effect give @s minecraft:speed 30 1", "Applied effect Speed to Player248");
        assertSelected("enchant @s minecraft:sharpness 5", "Applied enchantment Sharpness V to Player248's item");
    }

    @Test
    public void gamemodeMessageIsNotSelectedForOtherVerb() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "Set own game mode to Creative Mode", 100L, ChatMessageCapture.MessageSource.SYSTEM)
        );

        assertEquals(List.of(), CommandExecutor.selectMessagesForOutcome("time set day", messages));
    }

    private static void assertSelected(String command, String message) {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(message, 100L, ChatMessageCapture.MessageSource.SYSTEM)
        );
        assertEquals(List.of(message), CommandExecutor.selectMessagesForOutcome(command, messages));
    }

    @Test
    public void unknownElementErrorIsSelectedAndRejected() {
        List<ChatMessageCapture.CapturedMessage> messages = List.of(
            new ChatMessageCapture.CapturedMessage(
                "Can't find element 'minecraft:not_an_effect' of type 'minecraft:mob_effect'",
                100L,
                ChatMessageCapture.MessageSource.SYSTEM
            ),
            new ChatMessageCapture.CapturedMessage(
                "...s minecraft:not_an_effect<--[HERE]",
                110L,
                ChatMessageCapture.MessageSource.SYSTEM
            )
        );

        List<String> filtered = CommandExecutor.selectMessagesForOutcome("effect give @s minecraft:not_an_effect", messages);

        assertEquals("rejected_by_game", CommandOutcomeAnalyzer.analyze(true, filtered, "fallback").status());
    }
}
