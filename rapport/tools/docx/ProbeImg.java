import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.*;
public class ProbeImg {
  public static void main(String[] a) throws Exception {
    Path base = Path.of(a[0]);
    for (int i = 1; i <= 8; i++) {
      var f = base.resolve("word/media/image" + i + ".jpg").toFile();
      var img = ImageIO.read(f);
      System.out.println("image" + i + ".jpg " + img.getWidth() + "x" + img.getHeight());
    }
    System.out.println(Files.readString(base.resolve("word/_rels/document.xml.rels")));
  }
}
