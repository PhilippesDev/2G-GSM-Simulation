import java.lang.reflect.Method;
import java.util.*;

/**
 * COMPOSANT DE SONDAGE charge dans la JVM du simulateur par le class loader d'un MLet.
 * Lecture seule, par reflexion, sans aucun effet de bord sur la simulation :
 *   Window.VBDlist -> VBD.getMessageSendedCounter()      (envois du mobile emetteur)
 *   Window.VRDlist -> VRD.getReceivedMessageCount()       (receptions du mobile recepteur)
 *   Window.layers  -> LayerVisual (titre) / Station (Processed, Waiting)
 *   libelles reellement affiches (StationVisual, JTextField, JComboBox)
 */
public class Probe implements ProbeMBean {

    @Override
    public String info() {
        return "Sonde de lecture seule des compteurs du simulateur GSM";
    }

    @Override
    public String dump() {
        StringBuilder sb = new StringBuilder();
        try {
            Class<?> window = Class.forName("Graphics.Window");
            List<?> vbds = (List<?>) window.getField("VBDlist").get(null);
            List<?> vrds = (List<?>) window.getField("VRDlist").get(null);
            List<?> layers = (List<?>) window.getField("layers").get(null);

            List<Object> snapVbd = new ArrayList<>();
            List<Object> snapVrd = new ArrayList<>();
            List<Object> snapLayers = new ArrayList<>();
            synchronized (vbds) { snapVbd.addAll(vbds); }
            synchronized (vrds) { snapVrd.addAll(vrds); }
            synchronized (layers) { snapLayers.addAll(layers); }

            sb.append("VBD_COUNT=").append(snapVbd.size()).append('\n');
            for (Object v : snapVbd) {
                sb.append("VBD id=").append(call(v, "getID"))
                  .append(" sent=").append(call(v, "getMessageSendedCounter"))
                  .append(" state=").append(Boolean.TRUE.equals(call(v, "getIsWaiting")) ? "WAITING" : "ACTIVE")
                  .append(" freq=").append(call(v, "getFrequency"))
                  .append(" msg=\"").append(call(v, "getMessage")).append("\"\n");
            }
            sb.append("VRD_COUNT=").append(snapVrd.size()).append('\n');
            for (Object r : snapVrd) {
                sb.append("VRD id=").append(call(r, "getID"))
                  .append(" received=").append(call(r, "getReceivedMessageCount")).append('\n');
            }

            Class<?> layerVisual = Class.forName("Graphics.Visualisations.LayerVisual");
            sb.append("LAYER_COUNT=").append(snapLayers.size()).append('\n');
            for (int i = 0; i < snapLayers.size(); i++) {
                Object lv = snapLayers.get(i);
                String title = String.valueOf(layerVisual.getMethod("getTitle").invoke(lv));
                List<?> stations = new ArrayList<>((List<?>) layerVisual.getField("stationList").get(lv));
                sb.append("LAYER ").append(i + 1).append(" title=").append(title)
                  .append(" stations=").append(stations.size()).append('\n');
                for (Object st : stations) {
                    sb.append("  STATION id=").append(call(st, "getId"))
                      .append(" type=").append(call(st, "getType"))
                      .append(" processed=").append(call(st, "getProcessedMessageCounter"))
                      .append(" waiting=").append(call(st, "getWaitingMessageCounter")).append('\n');
                }
            }

            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            sb.append("LABELS=").append(labels()).append('\n');
        } catch (Throwable t) {
            sb.append("ERREUR=").append(t).append('\n');
        }
        return sb.toString();
    }

    private static String labels() {
        StringBuilder sb = new StringBuilder();
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            if (w instanceof javax.swing.JFrame && w.isVisible()) {
                collect(w, sb);
            }
        }
        return sb.toString();
    }

    private static void collect(java.awt.Component c, StringBuilder sb) {
        if (c instanceof javax.swing.JTextField) {
            String t = ((javax.swing.JTextField) c).getText();
            if (t != null && t.contains("Phone Number")) sb.append("[ID ").append(t).append("] ");
        }
        if (c instanceof javax.swing.JComboBox) {
            sb.append("[STATUS ").append(((javax.swing.JComboBox<?>) c).getSelectedItem()).append("] ");
        }
        String cn = c.getClass().getName();
        if (cn.equals("Graphics.Visualisations.StationVisual")) {
            sb.append("{");
            for (java.awt.Component sub : ((java.awt.Container) c).getComponents()) {
                if (sub instanceof javax.swing.JLabel) sb.append(((javax.swing.JLabel) sub).getText()).append(" | ");
            }
            sb.append("} ");
        }
        if (cn.equals("Graphics.Visualisations.VRDvisual")) {
            for (java.awt.Component sub : ((java.awt.Container) c).getComponents()) {
                if (sub instanceof javax.swing.JLabel) sb.append("(").append(((javax.swing.JLabel) sub).getText()).append(") ");
            }
        }
        if (c instanceof java.awt.Container) {
            for (java.awt.Component sub : ((java.awt.Container) c).getComponents()) collect(sub, sb);
        }
    }

    private static Object call(Object o, String m) {
        if (o == null) return "?";
        try {
            Method mm = o.getClass().getMethod(m);
            return mm.invoke(o);
        } catch (Throwable t) {
            return "!";
        }
    }
}
