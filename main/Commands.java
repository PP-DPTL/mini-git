import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

// The terminal. Reads a line, runs the matching command, prints the result.
public class Commands { 

    private final Controller repo;
    private final Map<String, String> pending = new LinkedHashMap<>();   // like git's staging area

    Commands(Controller repo) {
        this.repo = repo;
    }

    void run() {
    System.out.println("Mini Git. Write 'help' for the commands.");
        try (Scanner in = new Scanner(System.in)) {
            while (true) {
                System.out.print("> ");
                if (!in.hasNextLine()) return;
                List<String> words = split(in.nextLine());
                if (words.isEmpty()) continue;
                try {
                    if (!execute(words)) return;
                } catch (RuntimeException e) {
                    System.out.println("error: " + e.getMessage());
                }
            }
        }
    }

    // Returns false when the user wants to quit.
    private boolean execute(List<String> words) {
        String command = words.get(0);
        List<String> args = words.subList(1, words.size());
        switch (command) {
            case "add"    -> add(args);
            case "status" -> status();
            case "commit" -> commit(args);
            case "log"    -> log();
            case "diff"   -> diff(args);
            case "view"   -> view(args);
            case "gen"    -> gen(args);
            case "help"   -> help();
            case "quit", "exit" -> { return false; }
            default -> System.out.println("unknown command '" + command + "' (try 'help')");
        }
        return true;
    }

    // ---------------------------------------------------------------------
    // Commands
    // ---------------------------------------------------------------------

    // add <file> <contents>
    private void add(List<String> args) {
        if (args.size() < 2) throw new IllegalArgumentException("usage: add <file> <contents>");
        pending.put(args.get(0), String.join(" ", args.subList(1, args.size())));
        System.out.println("pending " + args.get(0));
    }

    private void status() {
        System.out.println("commits: " + repo.log().size());
        if (pending.isEmpty()) {
            System.out.println("nothing pending");
        } else {
            pending.forEach((file, text) -> System.out.println("pending: " + file + " = " + text));
        }
    }

    // commit -m "message"
    private void commit(List<String> args) {
        if (args.size() < 2 || !args.get(0).equals("-m")) {
            throw new IllegalArgumentException("usage: commit -m \"message\"");
        }
        String message = String.join(" ", args.subList(1, args.size()));
        int files = pending.size();
        repo.commit(message, "me", new LinkedHashMap<>(pending));
        pending.clear();                                   // only after the commit worked
        System.out.println("[" + repo.getLastCommit().getId() + "] " + message + " (" + files + " file(s))");
    }

    private void log() {
        List<Commit> all = repo.log();                    // newest first
        if (all.isEmpty()) {
            System.out.println("no commits yet");
            return;
        }
        for (int i = 0; i < all.size(); i++) {
            Commit c = all.get(i);
            System.out.println(c.getId() + "  " + c.getMessage() + "   [HEAD" + (i == 0 ? "" : "~" + i) + "]");
        }
    }

    // diff            -> HEAD~1 and HEAD
    // diff <a>        -> parent of a and a
    // diff <a> <b>    -> a and b
    private void diff(List<String> args) {
        Commit[] pair = pair(args);
        List<String> result = new ArrayList<>(repo.diff(pair[0], pair[1]));
        Collections.sort(result);
        if (result.isEmpty()) System.out.println("no changes");
        else result.forEach(System.out::println);
    }


    // view -c ...  folds subtrees that are shared with the previous commit into one box.
    private void view(List<String> args) {
        List<String> rest = new ArrayList<>(args);
        boolean collapse = rest.remove("-c");
        Commit[] pair = pair(rest);
        List<String> result = new ArrayList<>(repo.diff(pair[0], pair[1]));
        Collections.sort(result);
        Commit[] shown = (pair[0] == null) ? new Commit[]{pair[1]} : pair;
        if (collapse) TreeView.showCollapsed("diff: " + result, shown);
        else TreeView.show("diff: " + result, shown);
    }

    // gen <commits> <files>: first commit has <files> files, every later commit changes one of them.
    private void gen(List<String> args) {
        if (args.size() != 2) throw new IllegalArgumentException("usage: gen <commits> <files>");
        int commits = Integer.parseInt(args.get(0));
        int files = Integer.parseInt(args.get(1));
        if (commits < 1 || files < 1) throw new IllegalArgumentException("both numbers must be at least 1");

        Map<String, String> first = new LinkedHashMap<>();
        for (int i = 0; i < files; i++) first.put(fileName(i), "v1");
        repo.commit("gen 1", "me", first);
        for (int k = 2; k <= commits; k++) {
            repo.commit("gen " + k, "me", Map.of(fileName((k - 2) % files), "v" + k));
        }
        System.out.println(commits + " commit(s) made, " + files + " file(s)");
    }

    private void help() {
        System.out.println("""
                add <file> <contents>       add a file to pending (new or changed)
                status                      show what is pending
                commit -m "message"         commit everything pending
                log                         list commits, newest first
                diff [<a>] [<b>]            show what changed (see below)
                view [-c] [<a>] [<b>]       same, but draws the trees in a window. -c view a more condenced version.
                gen <commits> <files>       make test data quickly
                quit
                A commit can be written as HEAD, HEAD~1, HEAD~2 ... or the start of its id.
                diff alone compares HEAD~1 with HEAD. diff <a> compares a with its parent.""");
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private Commit[] pair(List<String> args) {
        if (args.size() >= 2) return new Commit[]{resolve(args.get(0)), resolve(args.get(1))};
        Commit newer = resolve(args.isEmpty() ? "HEAD" : args.get(0));
        return new Commit[]{newer.getParent(), newer};
    }

    // HEAD, HEAD~n, or the beginning of a commit id.
    private Commit resolve(String ref) {
        List<Commit> all = repo.log();                    // newest first
        if (all.isEmpty()) throw new IllegalArgumentException("no commits yet");
        if (ref.equals("HEAD")) return all.get(0);
        if (ref.startsWith("HEAD~")) {
            int n = Integer.parseInt(ref.substring(5));
            if (n < 0 || n >= all.size()) throw new IllegalArgumentException(ref + " does not exist");
            return all.get(n);
        }
        Commit match = null;
        for (Commit c : all) {
            if (c.getId().startsWith(ref)) {
                if (match != null) throw new IllegalArgumentException("more than one commit starts with " + ref);
                match = c;
            }
        }
        if (match == null) throw new IllegalArgumentException("unknown commit " + ref);
        return match;
    }

    private static String fileName(int i) {
        return String.format("file%02d.txt", i);
    }

    // Splits on spaces, but keeps "text in quotes" together as one word.
    private static List<String> split(String line) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean inQuotes = false, started = false;
        for (char ch : line.toCharArray()) {
            if (ch == '"') {
                inQuotes = !inQuotes;
                started = true;
            } else if (Character.isWhitespace(ch) && !inQuotes) {
                if (started) words.add(word.toString());
                word.setLength(0);
                started = false;
            } else {
                word.append(ch);
                started = true;
            }
        }
        if (started) words.add(word.toString());
        return words;
    }
}
    

