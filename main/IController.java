import java.util.Map;

interface IController {
    void gitInit();
    void commit(String message, String author, Map<String, String> files);

}
