import java.util.*;
public class JsonParserTest {
    public static void main(String[] args) {
        String sample = "{\"data\":[{\"id\":1,\"title\":\"Doom \\u00e1rny\",\"is_available\":true,"+
                        "\"details\":null}],\"current_page\":1,\"last_page\":50,\"total\":1000}";
        var parsed = (Map<?, ?>) RetroClient.Json.parse(sample);
        if (!(parsed.get("current_page") instanceof Long)) throw new RuntimeException("int parse fail");
        var game = (Map<?, ?>) ((List<?>)parsed.get("data")).get(0);
        if (!Long.valueOf(1).equals(game.get("id"))) throw new RuntimeException("id fail");
        if (!"Doom árny".equals(game.get("title"))) throw new RuntimeException("utf8 fail");
        if (!Boolean.TRUE.equals(game.get("is_available"))) throw new RuntimeException("bool fail");
        var obj = (Map<?, ?>) RetroClient.Json.parse("{\"x\":-1.5e+2,\"y\":[]}");
        if (!Double.valueOf(-150).equals(obj.get("x"))) throw new RuntimeException("double fail");
        try { RetroClient.Json.parse("{x}"); throw new RuntimeException("should reject"); }
        catch(IllegalArgumentException expected) {}
        System.out.println("JSON feldolgozo: OK");
    }
}
