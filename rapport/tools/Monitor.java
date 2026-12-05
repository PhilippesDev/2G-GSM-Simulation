import com.sun.tools.attach.VirtualMachine;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;
import javax.management.*;
import javax.management.remote.*;
import javax.management.remote.rmi.*;

/**
 * MONITEUR (outil du rapport) - lecture seule des compteurs du simulateur GSM.
 *
 * Usage : java --add-modules jdk.attach -Djava.rmi.server.hostname=127.0.0.1 -cp tools Monitor <pid>
 *
 * Principe :
 *  1. Attach API : demarre (si besoin) l'agent de gestion LOCAL de la JVM du simulateur.
 *  2. Connexion JMX. Le chargeur de classes de l'agent (le "serveur de classes" de l'agent de
 *     gestion local) est un champ prive de la connexion RMI ; on le retrouve par reflexion.
 *  3. probe.jar declare une entree "Class-Path" vers la bibliotheque distante, le serveur
 *     distant instancie donc la classe Probe avec ce chargeur.
 *  4. Probe.dump() lit les compteurs (VBD, VRD, stations) sans rien modifier.
 */
public class Monitor {

    public static void main(String[] args) throws Exception {
        if (args.length < 1) { System.out.println("usage: Monitor <pid> [probe.jar]"); return; }
        String pid = args[0];
        File jar = new File(args.length > 1 ? args[1] : "probe.jar");
        if (!jar.exists()) { System.out.println("ECHEC: probe.jar introuvable (" + jar + ")"); return; }

        VirtualMachine vm = VirtualMachine.attach(pid);
        String addr;
        try {
            addr = vm.startLocalManagementAgent();
        } finally {
            vm.detach();
        }

        JMXConnector conn = JMXConnectorFactory.connect(new JMXServiceURL(addr));
        try {
            ClassLoader remote = findRemoteLoader(conn, 0);
            if (remote == null) { System.out.println("ECHEC: chargeur distant non trouve"); return; }
            Class<?> probe = Class.forName("Probe", true, remote);
            System.out.println(String.valueOf(probe.getMethod("dump").invoke(null)));
        } finally {
            conn.close();
        }
    }

    /** Parcours recursif (limite) de la connexion pour trouver le chargeur de classes distant. */
    private static ClassLoader findRemoteLoader(Object root, int depth) {
        Set<Integer> seen = new HashSet<>();
        Deque<Object[]> stack = new ArrayDeque<>();
        stack.push(new Object[]{root, 0});
        while (!stack.isEmpty()) {
            Object[] item = stack.pop();
            Object cur = item[0];
            int d = (Integer) item[1];
            if (cur == null || d > (depth + 4)) continue;
            if (!seen.add(System.identityHashCode(cur))) continue;
            if (cur instanceof ClassLoader) {
                ClassLoader cl = (ClassLoader) cur;
                if (cl instanceof URLClassLoader) {
                    URL[] urls = ((URLClassLoader) cl).getURLs();
                    if (urls != null && urls.length > 0) {
                        boolean isRemote = false;
                        for (URL u : urls) if (u.toString().contains("gsmprobe") || u.toString().contains("Temp")) isRemote = true;
                        if (isRemote || true) { System.err.println("ClassLoader: " + cl + " urls=" + Arrays.toString(urls)); return cl; }
                    }
                }
            }
            if (cur.getClass().isArray()) continue;
            Class<?> c = cur.getClass();
            while (c != null) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    Class<?> t = f.getType();
                    if (t.isPrimitive() || t.getName().startsWith("java.lang.String")) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(cur);
                        if (v == null) continue;
                        if (v instanceof ClassLoader) {
                            stack.push(new Object[]{v, d});
                        } else if (v instanceof MBeanServerConnection) {
                            stack.push(new Object[]{v, d + 1});
                        } else if (v instanceof RMIConnection) {
                            stack.push(new Object[]{v, d + 1});
                        } else if (t.getName().startsWith("java.util.Map")) {
                            for (Object e : ((Map<?, ?>) v).keySet()) stack.push(new Object[]{e, d + 1});
                            for (Object e : ((Map<?, ?>) v).values()) stack.push(new Object[]{e, d + 1});
                        }
                    } catch (Throwable ignored) { }
                }
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
