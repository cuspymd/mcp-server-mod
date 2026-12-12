package cuspymd.mcp.mod.command;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CommandOutcomeAnalyzerTest {

    @Test
    public void successMessageIsClassifiedAsApplied() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Successfully filled 4 block(s)"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertTrue(outcome.applied());
        assertEquals("applied", outcome.status());
        assertEquals("Successfully filled 4 block(s)", outcome.summary());
    }

    @Test
    public void failureMessageIsClassifiedAsRejectedByGame() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Carrot cannot support that enchantment"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertFalse(outcome.applied());
        assertEquals("rejected_by_game", outcome.status());
    }

    @Test
    public void noMessageIsClassifiedAsUnknown() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of(),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertNull(outcome.applied());
        assertEquals("unknown", outcome.status());
    }

    @Test
    public void holdingItemFailureIsClassifiedAsRejectedByGame() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Player691 is not holding any item"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertFalse(outcome.applied());
        assertEquals("rejected_by_game", outcome.status());
        assertEquals("Player691 is not holding any item", outcome.summary());
    }

    @Test
    public void gaveMessageIsClassifiedAsApplied() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Gave 1 [Dirt] to Player691"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertTrue(outcome.applied());
        assertEquals("applied", outcome.status());
        assertEquals("Gave 1 [Dirt] to Player691", outcome.summary());
    }

    @Test
    public void changedBlockMessageIsClassifiedAsApplied() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Changed the block at -24, 72, -29"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertTrue(outcome.applied());
        assertEquals("applied", outcome.status());
        assertEquals("Changed the block at -24, 72, -29", outcome.summary());
    }

    @Test
    public void setTimeMessageIsClassifiedAsApplied() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Set the time to 1000"),
            "fallback"
        );

        assertTrue(outcome.accepted());
        assertTrue(outcome.applied());
        assertEquals("applied", outcome.status());
        assertEquals("Set the time to 1000", outcome.summary());
    }

    // Issue #18: current success messages of time / gamemode / effect / enchant.
    @ParameterizedTest
    @ValueSource(strings = {
        "Set minecraft:overworld to time marker minecraft:day",
        "Set minecraft:overworld to 1000 tick(s)",
        "Set own game mode to Creative Mode",
        "Set Player248's game mode to Survival Mode",
        "Applied effect Speed to Player248",
        "Applied effect Speed to 3 targets",
        "Applied 2 effect(s) to Player248",
        "Applied 2 effect(s) to 3 targets",
        "Applied enchantment Sharpness V to Player248's item",
        "Applied enchantment Sharpness V to 2 entities"
    })
    public void currentSuccessMessagesAreClassifiedAsApplied(String message) {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(true, List.of(message), "fallback");

        assertTrue(outcome.accepted());
        assertTrue(outcome.applied());
        assertEquals("applied", outcome.status());
        assertEquals(message, outcome.summary());
    }

    // No-op feedback must not be reported as a change.
    @ParameterizedTest
    @ValueSource(strings = {
        "Clock minecraft:overworld is already at time marker minecraft:day",
        "Clock minecraft:overworld is already set to 1000 tick(s)"
    })
    public void timeNoOpMessagesAreNotClassifiedAsApplied(String message) {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(true, List.of(message), "fallback");

        assertNotEquals("applied", outcome.status());
        assertNotEquals(Boolean.TRUE, outcome.applied());
    }

    @Test
    public void effectFailureIsNotClassifiedAsApplied() {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(
            true,
            List.of("Unable to apply this effect (target is either immune to effects, or has something stronger)"),
            "fallback"
        );

        assertNotEquals("applied", outcome.status());
    }

    @Test
    public void timeSetSuccessCoversAllForms() {
        assertTrue(CommandOutcomeAnalyzer.isTimeSetSuccess("Set the time to 1000"));
        assertTrue(CommandOutcomeAnalyzer.isTimeSetSuccess("Set minecraft:overworld to time marker minecraft:night"));
        assertTrue(CommandOutcomeAnalyzer.isTimeSetSuccess("Set minecraft:overworld to 6000 tick(s)"));
        assertFalse(CommandOutcomeAnalyzer.isTimeSetSuccess("Clock minecraft:overworld is already set to 6000 tick(s)"));
        assertFalse(CommandOutcomeAnalyzer.isTimeSetSuccess("The time is 6000"));
        assertFalse(CommandOutcomeAnalyzer.isTimeSetSuccess(null));
    }

    // Failure messages that previously matched no failure marker.
    @ParameterizedTest
    @ValueSource(strings = {
        "Can't find element 'minecraft:not_an_effect' of type 'minecraft:mob_effect'",
        "Can't find tag 'minecraft:nope' of type 'minecraft:block'",
        "Can't give more than 6400 of [Diamond]",
        "Could not set the block",
        "Could not parse command: test",
        "Unable to apply this effect (target is either immune to effects, or has something stronger)",
        "Unable to summon entity",
        "Unable to apply 2 effect(s) (Player248 is either immune to effects, or has something stronger)",
        "That player does not exist",
        "Time marker minecraft:nope does not exist for clock minecraft:overworld",
        "No blocks were filled",
        "No blocks were cloned",
        "Nothing changed. Targets either have no item in their hands or the enchantment could not be applied",
        "Too many blocks in the specified area (maximum 32768, but specified 132651)"
    })
    public void failureMessagesAreClassifiedAsRejectedByGame(String message) {
        CommandOutcomeAnalyzer.Outcome outcome = CommandOutcomeAnalyzer.analyze(true, List.of(message), "fallback");

        assertTrue(outcome.accepted());
        assertFalse(outcome.applied());
        assertEquals("rejected_by_game", outcome.status());
        assertEquals(message, outcome.summary());
    }
}
