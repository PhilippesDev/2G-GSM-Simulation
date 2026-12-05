import com.sun.tools.attach.VirtualMachine;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;
import javax.management.remote.*;
import javax.management.remote.rmi.*;

/** Diagnostic : affiche la structure des objets de la connexion JMX locale. */
public class Explore {
    public static void main(String[] a) throws Exception {
        VirtualMachine vm = VirtualMachine.attach(a[0]);
        String addr;
        try { addr = vm.startLocalManagementAgent(); } finally { vm.detach(); }
        System.out.println("addr=" + addr);
        JMXConnector conn = JMXConnectorFactory.connect(new JMXServiceURL(addr));
        dump(conn, 0, new HashSet<>());
        conn.close();
    }

    static void dump(Object o, int d, Set<Integer> seen) throws Exception {
        if (o == null || d > 6) return;
        if (!seen.add(System.identityHashCode(o))) return;
        String pad = "  ".repeat(d);
        Class<?> c = o.getClass();
        System.out.println(pad + "- " + c.getName());
        while (c != null && !c.getName().startsWith("java.lang.Object")) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> t = f.getType();
                if (t.isPrimitive()) continue;
                Object v;
                try { f.setAccessible(true); v = f.get(o); } catch (Throwable e) { continue; }
                String tn = v == null ? t.getSimpleName() : v.getClass().getName();
                boolean deep = (v instanceof mok) || tn.startsWith("javax.management") || tn.startsWith("com.sun.jmx") || tn.startsWith("java.util") || tn.startsWith("sun.rmi");
                System.out.println(pad + "  " + f.getName() + " : " + tn);
                if (deep && v != null && !(v instanceof String)) {
                    if (v instanceof ClassLoader) { System.out.println(pad + "    [CLASSLOADER] URLs=" + Arrays.toString(((URLClassLoader) v).getURLs())); }
                    else dump(v, d + 1, seen);
                }
            }
            c = c.getSuperclass();
        }
    }
    interface mok { }
}
