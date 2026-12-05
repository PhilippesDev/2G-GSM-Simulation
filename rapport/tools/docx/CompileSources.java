import javax.tools.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Compile des sources Java via l'API javax.tools (contourne les lanceurs .exe bloques). */
public class CompileSources {
    public static void main(String[] args) throws Exception {
        String out = args[0];
        List<String> files = new ArrayList<>();
        for (int i = 1; i < args.length; i++) files.add(args[i]);
        JavaCompiler c = ToolProvider.getSystemJavaCompiler();
        if (c == null) throw new IllegalStateException("JDK requis (javax.tools indisponible)");
        DiagnosticCollector<JavaFileObject> d = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = c.getStandardFileManager(d, null, StandardCharsets.UTF_8)) {
            Boolean ok = c.getTask(null, fm, d, List.of("-encoding", "UTF-8", "-d", out), null,
                    fm.getJavaFileObjectsFromStrings(files)).call();
            for (Diagnostic<? extends JavaFileObject> x : d.getDiagnostics()) {
                System.err.println(x.getKind() + ": " + x.getSource() + ":" + x.getLineNumber() + " " + x.getMessage(null));
            }
            System.out.println("COMPILE_OK=" + ok);
            if (!ok) System.exit(1);
        }
    }
}
