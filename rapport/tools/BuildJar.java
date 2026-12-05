import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Construit probe.jar : classes Probe/ProbeMBean + entree Class-Path vers la bibliotheque distante. */
public class BuildJar {
    public static void main(String[] args) throws Exception {
        Path build = Path.of(args[0]);
        Path out = Path.of(args[1]);
        String classPath = args.length > 2 ? args[2] : "";
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (!classPath.isEmpty()) mf.getMainAttributes().put(Attributes.Name.CLASS_PATH, classPath);
        try (JarOutputStream jo = new JarOutputStream(Files.newOutputStream(out), mf)) {
            for (String n : new String[]{"Probe.class", "ProbeMBean.class"}) {
                jo.putNextEntry(new JarEntry(n));
                jo.write(Files.readAllBytes(build.resolve(n)));
                jo.closeEntry();
            }
        }
        System.out.println("jar ecrit: " + out + " Class-Path=" + classPath);
    }
}
