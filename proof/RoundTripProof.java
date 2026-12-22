import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Design experiment on fixed fixtures. No PlantUML engine or UI.
 * The production parser must supply validated token spans instead of these fixture locators.
 * Run from project root with java proof/RoundTripProof.java
 */
public final class RoundTripProof {
    record Patch(int start, int end, String before, String after) {}

    static String apply(String source, long currentRev, long baseRev, List<Patch> edits) {
        if (baseRev != currentRev) throw new IllegalArgumentException("stale revision");
        var sorted = edits.stream().sorted(Comparator.comparingInt(Patch::start).reversed()).toList();
        var result = new StringBuilder(source);
        int next = source.length() + 1;
        for (var p : sorted) {
            if (p.start < 0 || p.start > p.end || p.end > source.length()
                    || p.start == next || p.end > next
                    || !source.substring(p.start, p.end).equals(p.before))
                throw new IllegalArgumentException("invalid patch");
            result.replace(p.start, p.end, p.after);
            next = p.start;
        }
        return result.toString();
    }

    static String read(String name, String eol) throws Exception {
        return Files.readString(Path.of("examples", name + ".puml")).replace("\r\n", "\n").replace("\n", eol);
    }

    static void same(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError("Unexpected text difference");
    }

    static void reject(Runnable op) {
        try { op.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejection");
    }

    static void activity(String eol) throws Exception {
        String input = read("activity", eol);
        String action = "Преобразовать ответ";
        int at = input.indexOf(":" + action);
        String marker = "/' @proplantuml v1 xy 320 480 '/ ";
        String moved = apply(input, 1, 1, List.of(new Patch(at, at, "", marker)));
        same(read("activity-moved", eol), moved);
        same(input, apply(moved, 2, 2, List.of(new Patch(at, at + marker.length(), marker, ""))));

        int label = moved.indexOf(action);
        int beforeOk = moved.indexOf("    :Вернуть 200");
        String step = "    :Записать результат обработки;" + eol;
        String edited = apply(moved, 2, 2, List.of(
            new Patch(label, label + action.length(), action, "Сопоставить статус с кодом ответа"),
            new Patch(beforeOk, beforeOk, "", step)));
        same(read("activity-edited", eol), edited);

        int from = edited.indexOf(step);
        int to = edited.indexOf("    :Вернуть 504");
        String changed = apply(edited, 3, 3, List.of(
            new Patch(from, from + step.length(), step, ""), new Patch(to, to, "", step)));
        same(read("activity-reordered", eol), changed);
        int removeAt = changed.indexOf(step);
        same(edited.replace(step, ""), apply(changed, 4, 4,
            List.of(new Patch(removeAt, removeAt + step.length(), step, ""))));
        String dup = read("activity-duplicate", eol);
        String word = "Записать статус";
        int last = dup.lastIndexOf(word);
        same(dup.replace("else (нет)" + eol + "  :" + word, "else (нет)" + eol + "  :Зафиксировать отказ"),
            apply(dup, 5, 5, List.of(new Patch(last, last + word.length(), word, "Зафиксировать отказ"))));
    }

    static void check(String eol) throws Exception {
        activity(eol);
        String source = read("components", eol);
        String pos = "' @proplantuml v1 pos Bus 320 144" + eol;
        int offset = source.indexOf("@enduml");
        String moved = apply(source, 1, 1, List.of(new Patch(offset, offset, "", pos)));
        same(read("components-moved", eol), moved);
        same(source, apply(moved, 2, 2, List.of(new Patch(offset, offset + pos.length(), pos, ""))));

        var changes = new ArrayList<Patch>();
        String old = "Интеграционная шина";
        int start = moved.indexOf(old);
        changes.add(new Patch(start, start + old.length(), old, "Шина интеграции"));
        // Only the alias of a declaration, endpoint tokens and position key in this sample.
        for (String anchor : List.of("] as Bus", "Portal  -->  Bus", "Bus --> Notify",
                "Notify ..> Bus", "Bus ..> Portal", "v1 pos Bus")) {
            int at = moved.indexOf(anchor) + anchor.indexOf("Bus");
            changes.add(new Patch(at, at + 3, "Bus", "ESB"));
        }
        same(read("components-edited", eol), apply(moved, 2, 2, changes));
        String extra = "' Bus" + eol + "Portal --> Bus : Bus" + eol;
        int endpoint = extra.indexOf("Bus", extra.indexOf("-->"));
        same("' Bus" + eol + "Portal --> ESB : Bus" + eol,
             apply(extra, 3, 3, List.of(new Patch(endpoint, endpoint + 3, "Bus", "ESB"))));

        String seq = read("sequence", eol);
        int first = seq.indexOf("participant");
        int second = seq.indexOf("participant", first + 1);
        int end = seq.indexOf(eol, second) + eol.length();
        String reordered = apply(seq, 4, 4, List.of(
            new Patch(first, end, seq.substring(first, end), seq.substring(second, end) + seq.substring(first, second))));
        same(read("sequence-moved", eol), reordered);
        System.out.println((eol.length() == 1 ? "LF" : "CRLF") + ": 11 text checks passed");
    }

    public static void main(String[] args) throws Exception {
        check("\n");
        check("\r\n");
        Patch p = new Patch(0, 1, "A", "B");
        reject(() -> apply("A", 2, 1, List.of(p)));
        reject(() -> apply("C", 1, 1, List.of(p)));
        reject(() -> apply("A", 1, 1, List.of(p, p)));
        reject(() -> apply("AB", 1, 1, List.of(new Patch(0, 2, "AB", ""), new Patch(1, 2, "B", ""))));
        reject(() -> apply("A", 1, 1, List.of(new Patch(-1, 0, "", ""))));
        System.out.println("5 invalid transactions rejected");
    }
}
