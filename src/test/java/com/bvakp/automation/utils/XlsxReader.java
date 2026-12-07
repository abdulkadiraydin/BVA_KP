package com.bvakp.automation.utils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Kütüphanesiz, basit xlsx okuyucu. xlsx bir zip dosyasıdır; sayfalar ve metinler içindeki XML
 * dosyalarından okunur. Yalnızca "A sütunu etiket, B sütunu değer" düzenindeki sayfalar içindir.
 */
public final class XlsxReader {

    private XlsxReader() {}

    /**
     * Verilen sayfayı A → B eşlemesi olarak döndürür (ör. "Toplam İndirme" → "2061.0"). Başlık
     * satırı da eşlemeye girer. Sayısal ve tarih hücreler ham değerleriyle gelir.
     */
    public static Map<String, String> sayfaOkuma(Path dosya, String sayfaAdi) throws IOException {
        try (ZipFile zip = new ZipFile(dosya.toFile())) {
            List<String> metinler = ortakMetinleriOkuma(zip);
            Document sayfa = xmlOkuma(zip, sayfaYolunuBulma(zip, sayfaAdi));

            Map<String, String> sonuc = new LinkedHashMap<>();
            NodeList satirlar = sayfa.getElementsByTagName("row");
            for (int i = 0; i < satirlar.getLength(); i++) {
                NodeList hucreler = ((Element) satirlar.item(i)).getElementsByTagName("c");
                String etiket = null;
                String deger = null;
                for (int j = 0; j < hucreler.getLength(); j++) {
                    Element hucre = (Element) hucreler.item(j);
                    String sutun = hucre.getAttribute("r").replaceAll("\\d", "");
                    if (sutun.equals("A")) {
                        etiket = hucreDegeri(hucre, metinler);
                    } else if (sutun.equals("B")) {
                        deger = hucreDegeri(hucre, metinler);
                    }
                }
                if (etiket != null) {
                    sonuc.put(etiket, deger);
                }
            }
            return sonuc;
        }
    }

    /** Excel tarih sayısını (ör. 46335.0) LocalDate'e çevirir. */
    public static java.time.LocalDate tarihCevirme(String excelSayisi) {
        return java.time.LocalDate.of(1899, 12, 30).plusDays((long) Double.parseDouble(excelSayisi));
    }

    /** Sayfa adından sayfanın zip içindeki yolunu bulur (workbook.xml → workbook.xml.rels). */
    private static String sayfaYolunuBulma(ZipFile zip, String sayfaAdi) throws IOException {
        String iliskiId = null;
        NodeList sayfalar = xmlOkuma(zip, "xl/workbook.xml").getElementsByTagName("sheet");
        for (int i = 0; i < sayfalar.getLength(); i++) {
            Element sayfa = (Element) sayfalar.item(i);
            if (sayfa.getAttribute("name").equals(sayfaAdi)) {
                iliskiId = sayfa.getAttribute("r:id");
            }
        }
        if (iliskiId == null) {
            throw new IllegalArgumentException("Excel'de '" + sayfaAdi + "' sayfası yok.");
        }

        NodeList iliskiler =
                xmlOkuma(zip, "xl/_rels/workbook.xml.rels").getElementsByTagName("Relationship");
        for (int i = 0; i < iliskiler.getLength(); i++) {
            Element iliski = (Element) iliskiler.item(i);
            if (iliski.getAttribute("Id").equals(iliskiId)) {
                String hedef = iliski.getAttribute("Target");
                return hedef.startsWith("/") ? hedef.substring(1) : "xl/" + hedef;
            }
        }
        throw new IllegalStateException("'" + sayfaAdi + "' sayfasının dosyası bulunamadı.");
    }

    /** sharedStrings.xml'deki metinleri sırasıyla döndürür; dosya yoksa boş liste. */
    private static List<String> ortakMetinleriOkuma(ZipFile zip) throws IOException {
        List<String> metinler = new ArrayList<>();
        if (zip.getEntry("xl/sharedStrings.xml") == null) {
            return metinler;
        }
        NodeList ogeler = xmlOkuma(zip, "xl/sharedStrings.xml").getElementsByTagName("si");
        for (int i = 0; i < ogeler.getLength(); i++) {
            metinler.add(ogeler.item(i).getTextContent());
        }
        return metinler;
    }

    /** Hücrenin değeri: ortak metin, satır içi metin ya da ham değer. Boş hücrede null. */
    private static String hucreDegeri(Element hucre, List<String> metinler) {
        String tur = hucre.getAttribute("t");
        if (tur.equals("inlineStr")) {
            return hucre.getTextContent();
        }
        NodeList v = hucre.getElementsByTagName("v");
        if (v.getLength() == 0) {
            return null;
        }
        String ham = v.item(0).getTextContent();
        return tur.equals("s") ? metinler.get(Integer.parseInt(ham)) : ham;
    }

    /** Zip içindeki XML dosyasını dış varlık (XXE) kapalı olarak okur. */
    private static Document xmlOkuma(ZipFile zip, String yol) throws IOException {
        ZipEntry giris = zip.getEntry(yol);
        if (giris == null) {
            throw new IllegalStateException("xlsx içinde " + yol + " yok; dosya bozuk olabilir.");
        }
        try (InputStream girdi = zip.getInputStream(giris)) {
            DocumentBuilderFactory fabrika = DocumentBuilderFactory.newInstance();
            fabrika.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            fabrika.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            fabrika.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            fabrika.setExpandEntityReferences(false);
            DocumentBuilder okuyucu = fabrika.newDocumentBuilder();
            return okuyucu.parse(girdi);
        } catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
            throw new IOException(yol + " okunamadı.", e);
        }
    }
}