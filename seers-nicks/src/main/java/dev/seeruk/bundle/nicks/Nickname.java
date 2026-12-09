package dev.seeruk.bundle.nicks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextComponents;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.network.chat.Component;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * A nickname exactly as it was typed, so it can be formatted again if the formatting rules change.
 *
 * @param input   The nickname as it was typed, including any formatting tags.
 * @param trusted Whether it was set in a trusted context, where any formatting tags are allowed.
 */
public record Nickname(String input, boolean trusted) {
    public static final String PREFIX = "≈";
    public static final int MAX_LENGTH = 15;

    // Letters from Cyrillic and Greek that look like Latin ones, in the same position in `LATIN`
    private static final String LOOKALIKES =
        "АВЕКМНОРСТХУЅІЈԚԜҮҺӀаеорсухѕіјһԁԛԝӏүкΑΒΕΖΗΙΚΜΝΟΡΤΥΧαικνορυχϲϳ";
    private static final String LATIN =
        "ABEKMHOPCTXYSIJQWYHIaeopcyxsijhdqwlykABEZHIKMNOPTYXaikvopuxcj";

    // Hangul fillers and the blank Braille pattern, which are letters (or symbols) that show
    // nothing at all
    private static final Set<Integer> FILLERS = Set.of(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800);

    public static final Codec<Nickname> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("input").forGetter(Nickname::input),
        Codec.BOOL.fieldOf("trusted").forGetter(Nickname::trusted)
    ).apply(instance, Nickname::new));

    public Component format() {
        return trusted ? TextParsers.parseAsTrusted(input) : TextParsers.parseAsColours(input);
    }

    /**
     * The formatted nickname with {@link #PREFIX} in front, as it's shown.
     */
    public static Component prefixed(Component nickname) {
        return Component.literal(PREFIX).append(nickname);
    }

    /**
     * @param name      The formatted nickname.
     * @param trusted   Whether an admin is setting it, who can use anyone's username or nickname.
     * @param usernames Whether some text is another player's username.
     * @param nicknames Whether some text is another player's nickname.
     */
    public static Optional<NickEditResult.Failure> validate(
        Component name,
        boolean trusted,
        Predicate<String> usernames,
        Predicate<String> nicknames
    ) {
        final var text = name.getString();

        if (text.codePoints().allMatch(Nickname::isSpace)) {
            return Optional.of(new NickEditResult.BlankName());
        }

        if (isSpace(text.codePointAt(0)) || isSpace(text.codePointBefore(text.length()))) {
            return Optional.of(new NickEditResult.SurroundingWhitespace());
        }

        // Format characters (`Character.FORMAT`) and fillers can't be seen. Zero-width spaces can
        // hide a name, or make it look like another player's, and direction overrides reverse the
        // text after them, even past the end of the name.
        if (text.codePoints().anyMatch(point -> Character.getType(point) == Character.FORMAT || FILLERS.contains(point))) {
            return Optional.of(new NickEditResult.InvisibleCharacters());
        }

        if (TextComponents.length(text) > MAX_LENGTH) {
            return Optional.of(new NickEditResult.MaxLengthExceeded(MAX_LENGTH, name));
        }

        if (TextComponents.hasTooManyMarks(text)) {
            return Optional.of(new NickEditResult.TooManyMarks(TextComponents.MAX_MARKS));
        }

        if (!trusted && usernames.test(text)) {
            return Optional.of(new NickEditResult.UsernameTaken(text));
        }

        if (!trusted && nicknames.test(text)) {
            return Optional.of(new NickEditResult.NicknameTaken(text));
        }

        return Optional.empty();
    }

    /**
     * The text's skeleton, i.e. what's left of how it looks, so names that could be mistaken for
     * each other have the same one. It ignores case, accents (and other marks), invisible
     * characters, and fillers, and has Latin letters in place of Cyrillic and Greek ones that look
     * like them (e.g. Cyrillic "а"). Digits aren't swapped for letters, so "0" and "O" differ.
     */
    public static String skeleton(String text) {
        // Lookalikes are swapped before decomposing too, as decomposing turns some into letters
        // that don't look like Latin ones (e.g. the Greek lunate sigma "ϲ" into a final sigma "ς")
        final var decomposed = Normalizer.normalize(withLatinLetters(text), Normalizer.Form.NFKD);
        final var skeleton = new StringBuilder();
        decomposed.codePoints()
            .filter(point -> !isUnseen(point))
            .map(Nickname::latin)
            .forEach(skeleton::appendCodePoint);

        // Upper case first, so letters with no upper case of their own fold too (e.g. "ß" as "ss")
        return skeleton.toString().toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT);
    }

    // Marks drawn on the character before them, and characters that show nothing
    private static boolean isUnseen(int point) {
        final var type = Character.getType(point);
        return type == Character.NON_SPACING_MARK
            || type == Character.ENCLOSING_MARK
            || type == Character.FORMAT
            || FILLERS.contains(point);
    }

    private static int latin(int point) {
        final var index = LOOKALIKES.indexOf(point);
        return index < 0 ? point : LATIN.charAt(index);
    }

    // The text with Latin letters in place of the lookalikes in it
    private static String withLatinLetters(String text) {
        final var swapped = new StringBuilder();
        text.codePoints().map(Nickname::latin).forEach(swapped::appendCodePoint);
        return swapped.toString();
    }

    // Whitespace, and spaces Java doesn't count as whitespace (e.g. non-breaking spaces), which
    // still look like spaces in a name
    private static boolean isSpace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }
}
