package cuspymd.mcp.mod.command;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class CommandOutcomeAnalyzer {
    private static final List<String> FAILURE_MARKERS = List.of(
        "cannot",
        "failed",
        "unknown",
        "no entity was found",
        "is not holding any item",
        "invalid",
        "error",
        // "Can't find element '%s' of type '%s'", "Can't give more than %s of %s", ...
        "can't",
        "couldn't",
        // "Could not set the block", "Could not parse command: %s"
        "could not",
        // "Unable to apply this effect ...", "Unable to summon entity"
        "unable to",
        // "That player does not exist", "Time marker %s does not exist for clock %s"
        "does not exist",
        // "No blocks were filled" / "No blocks were cloned" (checked before the "filled" success marker)
        "no blocks were",
        // "Nothing changed. Targets either have no item in their hands ..." (enchant)
        "nothing changed",
        // "Too many blocks in the specified area (maximum %s, but specified %s)"
        "too many blocks"
    );

    private static final List<String> SUCCESS_MARKERS = List.of(
        "successfully",
        "teleported",
        "summoned",
        "given",
        "gave",
        "set the weather",
        "set the time",
        // time set <marker>: "Set %s to time marker %s"
        // (the no-op "Clock %s is already at time marker %s" says "at", not "to")
        "to time marker",
        "filled",
        "set block",
        "changed the block",
        // gamemode: "Set own game mode to %s" / "Set %s's game mode to %s"
        "game mode to",
        // effect give: "Applied effect %s to %s" (failure is "Unable to apply this effect ...")
        "applied effect",
        // effect give with several effects (26.4+, e.g. a tag): "Applied %s effect(s) to %s"
        // (failure is "Unable to apply %s effect(s) (...)", which has no "effect(s) to")
        "effect(s) to",
        // enchant: "Applied enchantment %s to %s's item"
        "applied enchantment"
    );

    // time set <ticks>: "Set %s to %s tick(s)". Anchored at the start so the no-op
    // "Clock %s is already set to %s tick(s)" is not treated as a change.
    private static final Pattern TIME_SET_TICKS = Pattern.compile("^set \\S+ to -?\\d+ tick\\(s\\)");

    private CommandOutcomeAnalyzer() {
    }

    static boolean hasFailureMarker(String message) {
        return containsAnyMarker(message, FAILURE_MARKERS);
    }

    static boolean hasSuccessMarker(String message) {
        return containsAnyMarker(message, SUCCESS_MARKERS) || isTimeSetTicks(message);
    }

    /**
     * Success feedback of the {@code time set} command, in any of its forms:
     * "Set the time to %s", "Set %s to time marker %s" or "Set %s to %s tick(s)".
     */
    static boolean isTimeSetSuccess(String message) {
        if (message == null) {
            return false;
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        return normalized.contains("set the time")
            || normalized.contains("to time marker")
            || isTimeSetTicks(normalized);
    }

    private static boolean isTimeSetTicks(String message) {
        return message != null
            && TIME_SET_TICKS.matcher(message.strip().toLowerCase(Locale.ROOT)).find();
    }

    static boolean hasKnownOutcomeMarker(String message) {
        return hasFailureMarker(message) || hasSuccessMarker(message);
    }

    public static Outcome analyze(boolean accepted, List<String> chatMessages, String fallbackSummary) {
        if (!accepted) {
            String summary = fallbackSummary != null && !fallbackSummary.isBlank()
                ? fallbackSummary
                : "Command was not accepted for execution";
            return new Outcome(false, false, "execution_error", summary);
        }

        Optional<String> firstFailure = firstMatching(chatMessages, CommandOutcomeAnalyzer::hasFailureMarker);
        if (firstFailure.isPresent()) {
            return new Outcome(true, false, "rejected_by_game", firstFailure.get());
        }

        Optional<String> firstSuccess = firstMatching(chatMessages, CommandOutcomeAnalyzer::hasSuccessMarker);
        if (firstSuccess.isPresent()) {
            return new Outcome(true, true, "applied", firstSuccess.get());
        }

        if (chatMessages != null && !chatMessages.isEmpty()) {
            return new Outcome(true, null, "unknown", chatMessages.get(0));
        }

        return new Outcome(true, null, "unknown", "No command feedback captured");
    }

    private static Optional<String> firstMatching(List<String> messages, Predicate<String> matcher) {
        if (messages == null || messages.isEmpty()) {
            return Optional.empty();
        }

        for (String message : messages) {
            if (matcher.test(message)) {
                return Optional.of(message);
            }
        }
        return Optional.empty();
    }

    private static boolean containsAnyMarker(String message, List<String> markers) {
        if (message == null || markers == null || markers.isEmpty()) {
            return false;
        }

        String normalized = message.toLowerCase(Locale.ROOT);
        for (String marker : markers) {
            if (normalized.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    public record Outcome(boolean accepted, Boolean applied, String status, String summary) {
    }
}
