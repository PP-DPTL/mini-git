public class Main {
    public static void main(String[] args) {
        new Commands(new Controller()).run();
        System.exit(0);   // also closes any tree window that is still open   
    }
}

