import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Ajoute la partie "experimentation - simulation" a TP2_2G_GSMPG.docx en conservant
 * le style et le contenu existants du document. Java pur : lecture du package docx
 * (ZipInputStream), insertion de paragraphes XML et des images dans word/media/,
 * reassemblage (ZipOutputStream).
 *
 * Usage : java AddSimulationPart <docxSource> <docxSortie> <dossierCaptures>
 */
public class AddSimulationPart {

    static final String NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    static final String NS_WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";
    static final String NS_A = "http://schemas.openxmlformats.org/drawingml/2006/main";
    static final String NS_PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture";

    // Largeur image (EMU) : 14,5 cm, hauteur = largeur * 9/16 pour une capture 16:9
    static final long IMG_CX = 5215000L;
    static final long IMG_CY = 2933437L;

    static String xmlEscape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Titre de section (meme mise en forme que "11. Ce que j'ai appris" : gras 16pt). */
    static String heading(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"100\" w:before=\"180\" w:lineRule=\"auto\"/><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:b w:val=\"1\"/><w:bCs w:val=\"1\"/><w:sz w:val=\"32\"/><w:szCs w:val=\"32\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Sous-titre (meme mise en forme que "3.1. La BTS ..." : gras 14,5pt). */
    static String subheading(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"80\" w:before=\"140\" w:lineRule=\"auto\"/><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:b w:val=\"1\"/><w:bCs w:val=\"1\"/><w:sz w:val=\"29\"/><w:szCs w:val=\"29\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Paragraphe de corps (13pt, comme le texte du document). */
    static String body(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"100\" w:before=\"40\" w:lineRule=\"auto\"/><w:rPr><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Puces "-" (mise en forme identique aux listes existantes). */
    static String bullet(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"50\" w:before=\"30\" w:lineRule=\"auto\"/><w:ind w:left=\"360\" w:firstLine=\"0\"/><w:rPr><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Ligne de schema en police a chasse fixe. */
    static String code(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"0\" w:before=\"0\" w:lineRule=\"auto\"/><w:ind w:left=\"360\" w:firstLine=\"0\"/></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\"/><w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Legende centree sous une image (10,5pt). */
    static String caption(String text) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"140\" w:before=\"20\" w:lineRule=\"auto\"/><w:jc w:val=\"center\"/><w:rPr><w:sz w:val=\"21\"/><w:szCs w:val=\"21\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:i w:val=\"1\"/><w:sz w:val=\"21\"/><w:szCs w:val=\"21\"/><w:rtl w:val=\"0\"/></w:rPr>"
             + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r></w:p>";
    }

    /** Paragraphe contenant l'image, meme structure que les images existantes du document. */
    static String image(String relId, String mediaName, int docPrId) {
        return "<w:p w:rsidR=\"00000000\" w:rsidDel=\"00000000\" w:rsidP=\"00000000\" w:rsidRDefault=\"00000000\" w:rsidRPr=\"00000000\">"
             + "<w:pPr><w:spacing w:after=\"120\" w:before=\"60\" w:lineRule=\"auto\"/><w:jc w:val=\"center\"/><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/></w:rPr></w:pPr>"
             + "<w:r w:rsidDel=\"00000000\" w:rsidR=\"00000000\" w:rsidRPr=\"00000000\"><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/></w:rPr>"
             + "<w:drawing><wp:inline distB=\"0\" distT=\"0\" distL=\"0\" distR=\"0\" xmlns:wp=\"" + NS_WP + "\">"
             + "<wp:extent cx=\"" + IMG_CX + "\" cy=\"" + IMG_CY + "\"/><wp:effectExtent b=\"0\" l=\"0\" r=\"0\" t=\"0\"/>"
             + "<wp:docPr id=\"" + docPrId + "\" name=\"" + mediaName + "\"/>"
             + "<a:graphic xmlns:a=\"" + NS_A + "\"><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">"
             + "<pic:pic xmlns:pic=\"" + NS_PIC + "\"><pic:nvPicPr><pic:cNvPr id=\"0\" name=\"" + mediaName + "\"/><pic:cNvPicPr preferRelativeResize=\"0\"/></pic:nvPicPr>"
             + "<pic:blipFill><a:blip r:embed=\"" + relId + "\" xmlns:r=\"" + NS_R + "\"/><a:srcRect b=\"0\" l=\"0\" r=\"0\" t=\"0\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
             + "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + IMG_CX + "\" cy=\"" + IMG_CY + "\"/></a:xfrm><a:prstGeom prst=\"rect\"/><a:ln/></pic:spPr>"
             + "</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>";
    }

    public static void main(String[] args) throws Exception {
        Path src = Path.of(args[0]);
        Path dst = Path.of(args[1]);
        Path caps = Path.of(args[2]);

        // 1) lecture du package
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(src))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                entries.put(e.getName(), zis.readAllBytes());
            }
        }
        if (!entries.containsKey("word/document.xml")) throw new IllegalStateException("document.xml absent");
        String docXml = new String(entries.get("word/document.xml"), StandardCharsets.UTF_8);
        String relsXml = new String(entries.get("word/_rels/document.xml.rels"), StandardCharsets.UTF_8);

        // 2) numeros libres pour les relations, les medias et les docPr
        int maxRid = 0;
        Matcher mr = Pattern.compile("Id=\"rId(\\d+)\"").matcher(relsXml);
        while (mr.find()) maxRid = Math.max(maxRid, Integer.parseInt(mr.group(1)));
        int maxMedia = 0;
        Matcher mm = Pattern.compile("media/image(\\d+)\\.(\\w+)").matcher(relsXml);
        while (mm.find()) maxMedia = Math.max(maxMedia, Integer.parseInt(mm.group(1)));
        int maxDocPr = 0;
        Matcher mp = Pattern.compile("<wp:docPr id=\"(\\d+)\"").matcher(docXml);
        while (mp.find()) maxDocPr = Math.max(maxDocPr, Integer.parseInt(mp.group(1)));
        System.out.println("rel_max=rId" + maxRid + " media_max=image" + maxMedia + " docPr_max=" + maxDocPr);

        // 3) images : capture -> media + relation
        String[] caps_ = {"etape_01.png", "etape_02.png", "etape_03.png", "etape_04.png", "etape_05.png", "etape_06.png", "etape_09.png", "etape_07.png"};
        List<String> relIds = new ArrayList<>();
        List<String> mediaNames = new ArrayList<>();
        int r = maxRid, m = maxMedia;
        for (String c : caps_) {
            Path p = caps.resolve(c);
            if (!Files.exists(p)) throw new FileNotFoundException("capture manquante : " + p);
            r++; m++;
            String relId = "rId" + r;
            String media = "image" + m + ".png";
            entries.put("word/media/" + media, Files.readAllBytes(p));
            relsXml = relsXml.replace("</Relationships>",
                    "<Relationship Id=\"" + relId + "\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/" + media + "\"/></Relationships>");
            relIds.add(relId);
            mediaNames.add(media);
        }

        // 4) contenu de la nouvelle section
        StringBuilder sb = new StringBuilder();
        int docPr = maxDocPr;
        sb.append(heading("13. Expérimentation : simulation d'un réseau GSM minimal"));
        sb.append(body("Pour vérifier concrètement le fonctionnement de la chaîne d'accès, j'ai utilisé un simulateur GSM en Java, projet libre disponible sur GitHub (GSM Simulation). L'application se lance avec un script lancer.bat et s'ouvre sur une fenêtre découpée en trois panneaux. J'ai réalisé, dans l'ordre, chaque manipulation décrite ci-dessous et j'ai photographié la fenêtre à chaque fois ; les captures présentées sont celles de l'application réellement en cours d'exécution."));

        sb.append(subheading("13.1. L'interface du simulateur"));
        sb.append(body("La fenêtre affiche trois panneaux : à gauche le panneau VBD pour le mobile émetteur, au centre le panneau LAYER qui contient les couches du réseau, à droite le panneau VRD pour le mobile récepteur. Le simulateur démarre avec l'architecture minimale BTS, BSC, BTS, où chaque couche contient déjà une station avec les compteurs Processed et Waiting à zéro. J'ai observé que les boutons Add servent à créer les mobiles, tandis que les boutons + et - ajoutent ou retirent une couche BSC."));
        docPr++; sb.append(image(relIds.get(0), mediaNames.get(0), docPr)).append(caption("Capture 1 : interface du simulateur au lancement."));

        sb.append(subheading("13.2. Création du mobile émetteur"));
        sb.append(body("J'ai cliqué sur Add dans le panneau VBD et j'ai saisi le message Bonjour GSM - test du TP. Le simulateur a créé un mobile émetteur portant le numéro +485041111112, avec son message, son curseur de fréquence et son bouton Stop. Comme aucun récepteur n'existait encore, le statut du mobile est resté sur WAITING et une boîte de dialogue m'a signalé qu'aucun VRD n'avait été trouvé. Ce mobile joue le rôle de station mobile qui émet vers le réseau."));
        docPr++; sb.append(image(relIds.get(1), mediaNames.get(1), docPr)).append(caption("Capture 2 : création du mobile émetteur et saisie du message."));

        sb.append(subheading("13.3. Création du mobile récepteur"));
        sb.append(body("J'ai ensuite cliqué sur Add dans le panneau VRD, ce qui a créé le récepteur +485041111113 avec son compteur Message count. J'ai remis le mobile émetteur sur le statut ACTIVE pour qu'il recommence à émettre. La première BTS affiche alors Waiting: 2 : les messages émis commencent à s'accumuler dans sa file d'attente. J'avais donc un émetteur et un récepteur, reliés par la chaîne BTS, BSC, BTS."));
        docPr++; sb.append(image(relIds.get(2), mediaNames.get(2), docPr)).append(caption("Capture 3 : le réseau est armé, émetteur ACTIVE et récepteur prêt."));

        sb.append(subheading("13.4. Observation du trajet du message"));
        sb.append(body("J'ai laissé le simulateur fonctionner quelques instants. La première BTS a traité 312 messages, la couche BSC une centaine par station, et la seconde BTS entre 96 et 302 selon les stations. Le récepteur affiche 893 messages reçus, ce qui montre que les messages partent bien du mobile, passent par la BTS, le BSC, puis une seconde BTS avant d'arriver au mobile récepteur. J'ai observé à chaque station le compteur Waiting, qui correspond aux messages encore en file d'attente."));
        docPr++; sb.append(image(relIds.get(3), mediaNames.get(3), docPr)).append(caption("Capture 4 : le trafic traverse réellement BTS, BSC puis BTS."));

        sb.append(subheading("13.5. Lecture des compteurs"));
        sb.append(body("J'ai comparé deux captures prises à quelques secondes d'intervalle. Les compteurs Processed augmentent régulièrement et les compteurs Waiting restent faibles, ce qui signifie que les files ne saturent pas. Le compteur Message count du récepteur suit la progression du trafic, alors que l'interface n'affiche pas le compteur d'envoi de l'émetteur. J'en déduis que toutes les stations traitent bien les messages sans les perdre."));
        docPr++; sb.append(image(relIds.get(4), mediaNames.get(4), docPr)).append(caption("Capture 5 : évolution des compteurs de traitement et de réception."));

        sb.append(subheading("13.6. Ajout puis retrait d'une couche BSC"));
        sb.append(body("J'ai cliqué sur le bouton + du panneau LAYER : une seconde couche BSC a été insérée au milieu. La pile est devenue BTS, BSC, BSC, BTS et j'ai vu les nouvelles stations se remplir avec Waiting: 5, c'est-à-dire une file pleine. Le récepteur continuait de recevoir, mais plus lentement, ce qui montre le retard apporté par un niveau de traitement supplémentaire."));
        docPr++; sb.append(image(relIds.get(5), mediaNames.get(5), docPr)).append(caption("Capture 6 : ajout d'une seconde couche BSC."));
        sb.append(body("J'ai cliqué sur le bouton - pour retirer cette couche. La pile est revenue à BTS, BSC, BTS et les stations des couches retirées ont cessé de progresser. Le trafic a repris normalement : le récepteur affiche 1572 messages reçus et le BSC restant assure seul l'acheminement."));
        docPr++; sb.append(image(relIds.get(6), mediaNames.get(6), docPr)).append(caption("Capture 7 : retrait de la couche BSC, retour à BTS puis BSC puis BTS."));

        sb.append(subheading("13.7. L'architecture complète en fonctionnement"));
        sb.append(body("La dernière capture montre l'ensemble fonctionnant en même temps. L'émetteur est ACTIVE, le message circule, la première BTS a traité 327 messages, le BSC entre 80 et 95, la seconde BTS jusqu'à 316, et le récepteur compte 936 messages. J'ai schématisé le chemin suivi par le message ainsi : Mobile puis BTS puis BSC puis BTS puis Mobile."));
        docPr++; sb.append(image(relIds.get(7), mediaNames.get(7), docPr)).append(caption("Capture 8 : architecture complète en fonctionnement."));

        sb.append(body("Chemin suivi par le message dans le simulateur :"));
        sb.append(code("Mobile -> BTS -> BSC -> BTS -> Mobile"));
        sb.append(code(""));
        sb.append(code("  +----------------+       +-------+       +-------+       +-------+       +----------------+"));
        sb.append(code("  | Mobile emetteur|       |  BTS  |       |  BSC  |       |  BTS  |       | Mobile         |"));
        sb.append(code("  | VBD            | ----> | Id 1  | ----> | Id 2  | ----> | Id 3  | ----> | recepteur VRD  |"));
        sb.append(code("  | +485041111112  |       |       |       |       |       |       |       | +485041111113  |"));
        sb.append(code("  +----------------+       +-------+       +-------+       +-------+       +----------------+"));

        sb.append(subheading("13.8. Ce que m'a montré la simulation"));
        sb.append(bullet("- Le mobile émet des messages vers la BTS de sa cellule, et le BSC achemine le trafic entre les BTS."));
        sb.append(bullet("- Les compteurs Processed et Waiting montrent le débit et la charge de chaque équipement."));
        sb.append(bullet("- Ajouter un second BSC ralentit la livraison, ce qui illustre le rôle du BSC dans le partage de charge."));
        sb.append(body("Le simulateur reste volontairement limité : il ne transporte pas de voix, il ne gère pas le handover et il n'introduit aucune notion de portée radio ou de puissance d'émission. Il permet donc d'observer l'acheminement et le contrôle de charge, mais pas les aspects radio du GSM étudiés dans le cours."));

        String section = sb.toString();

        // 5) insertion juste avant "12. Bibliographie"
        String marker = "12. Bibliographie";
        int pIdx = docXml.indexOf(marker);
        if (pIdx < 0) throw new IllegalStateException("marqueur '12. Bibliographie' introuvable");
        int pStart = docXml.lastIndexOf("<w:p ", pIdx);
        if (pStart < 0) throw new IllegalStateException("debut du paragraphe Bibliographie introuvable");
        docXml = docXml.substring(0, pStart) + section + docXml.substring(pStart);
        if (!section.contains("13. Expérimentation")) throw new IllegalStateException("erreur de construction");

        // 6) reassemblage du package
        entries.put("word/document.xml", docXml.getBytes(StandardCharsets.UTF_8));
        entries.put("word/_rels/document.xml.rels", relsXml.getBytes(StandardCharsets.UTF_8));
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(dst))) {
            for (Map.Entry<String, byte[]> en : entries.entrySet()) {
                ZipEntry ze = new ZipEntry(en.getKey());
                zos.putNextEntry(ze);
                zos.write(en.getValue());
                zos.closeEntry();
            }
        }
        System.out.println("OK docx genere : " + dst + " (" + Files.size(dst) + " octets, " + entries.size() + " entrees)");
    }
}
