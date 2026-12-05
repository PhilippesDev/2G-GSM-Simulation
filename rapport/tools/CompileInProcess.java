import javax.tools.*;
import java.util.*;

/**
 * Compile en processus (API javax.tools) : contourne le lanceur javac.exe, bloque dans
 * cet environnement.
 * Usage : java CompileInProcess <dir_classes> <fichier.java> [fichier.java ...]
 */
public class CompileInProcess {
    public static void main(String[] args) throws Exception {
        String outDir = args[0];
        List<String> files = new ArrayList<>();
        for (int i = 1; i < args.length; i++) files.add(args[i]);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) { System.err.println("COMPILER_INTROUVABLE (JRE au lieu de JDK)"); System.exit(2); }
        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(diags, null, java.nio.charset.StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromStrings(files);
            List<String> options = Arrays.asList("-encoding", "UTF-8", "-d", outDir);
            Boolean ok = compiler.getTask(null, fm, diags, options, null, units).call();
            for (Diagnostic<? extends JavaFileObject> d : diags.getDiagnostics()) {
                System.out.println(d.getKind() + ": " + d.getMessage(null));
            }
            System.out.println("COMPILE_OK=" + ok);
            System.exit(ok ? 0 : 1);
        }
    }
}
