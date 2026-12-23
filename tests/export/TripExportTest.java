package pt.rotadiaria.app;

import java.io.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

/** No Android or third-party dependencies. Only synthetic data. */
public final class TripExportTest {
    static int checks;
    static void eq(Object expected,Object actual) {
        if (!Objects.equals(expected,actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
        ++checks;
    }
    static class Recorder extends Writer {
        final StringBuilder data=new StringBuilder();
        public void write(char[] chars,int from,int length) { data.append(chars,from,length); }
        public void flush() { throw new AssertionError("caller owns Writer"); }
        public void close() { throw new AssertionError("caller owns Writer"); }
        public String toString(){return data.toString();}
    }
    // Independent CSV record parser, with doubled quotes and newlines inside quoted fields.
    static List<List<String>> records(String document) {
        List<List<String>> rows=new ArrayList<>(); List<String> row=new ArrayList<>();
        StringBuilder cell=new StringBuilder(); boolean quoted=false;
        for (int i=0;i<document.length();i++) {
            char c=document.charAt(i);
            if (c=='"') {
                if (quoted && i+1<document.length() && document.charAt(i+1)=='"') { cell.append('"'); i++; }
                else quoted=!quoted;
            } else if (!quoted && c==';') { row.add(cell.toString()); cell.setLength(0); }
            else if (!quoted && c=='\r' && i+1<document.length() && document.charAt(i+1)=='\n') {
                row.add(cell.toString()); rows.add(row); row=new ArrayList<>(); cell.setLength(0); i++;
            } else cell.append(c);
        }
        if (quoted || !row.isEmpty() || cell.length()!=0) throw new AssertionError("unfinished CSV record");
        return rows;
    }
    static List<String> row(DriveStore.Trip t) throws IOException {
        Recorder out=new Recorder(); TripExport.csv(out,Collections.singletonList(t)); return records(out.toString()).get(1);
    }
    static String gpx(DriveStore.Trip t,List<DriveStore.Point> pts) throws IOException {
        Recorder out=new Recorder(); TripExport.gpx(out,t,pts); return out.toString();
    }
    static Document parse(String xml) throws Exception {
        DocumentBuilderFactory f=DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        return f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }
    static DriveStore.Point point(double lat,double lon,double increment,long time) {
        DriveStore.Point p=new DriveStore.Point(); p.lat=lat; p.lon=lon; p.incrementalMeters=increment; p.time=time; return p;
    }
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("pt-PT")); TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
        DriveStore.Trip t=new DriveStore.Trip(); t.id=42; t.shiftId=2; t.start=1782864000123L; t.end=0;
        t.platform=" =FORMULA()"; t.paid=true; t.meters=12340.0; t.revenueCents=1199; t.costsCents=-301;
        t.note="São; João: \"paragem\"\r\nFim";
        Recorder out=new Recorder(); TripExport.csv(out,Collections.singletonList(t));
        List<List<String>> rows=records(out.toString()); eq(2,rows.size()); eq(11,rows.get(0).size());
        eq(Arrays.asList("42","2","2026-07-01T00:00:00.123Z","","' =FORMULA()","Sim","11,99","-3,01","12,340","GPS",t.note),rows.get(1));
        for (String suspect:new String[]{"+A1"," -A1","@x","\t=2+2","\rLinha","\nLinha","\u200b＝1+1","\u00a0＋12","－x","＠abc"}) {
            t.note=suspect; eq("'"+suspect,row(t).get(10));
        }
        t.note="Útil: 2+3"; eq(t.note,row(t).get(10)); t.platform=null; eq("",row(t).get(4));
        t.distanceManual=true; eq("Manual",row(t).get(9));
        t.paid=false; t.end=t.start+60000; eq("Não",row(t).get(5)); eq("2026-07-01T00:01:00.123Z",row(t).get(3));
        t.costsCents=Long.MIN_VALUE; eq("-92233720368547758,08",row(t).get(7));
        out=new Recorder(); TripExport.csv(out,Collections.emptyList()); eq(1,records(out.toString()).size());
        DriveStore.Shift s=new DriveStore.Shift(); s.start=t.start; s.id=2; out=new Recorder(); TripExport.shiftsCsv(out,Collections.singletonList(s));
        eq(Arrays.asList("2","2026-07-01T00:00:00.123Z",""),records(out.toString()).get(1));
        t.note="Teste & <letras>\r\n\u0001\uD800 🧭";
        List<DriveStore.Point> pts=Arrays.asList(point(0.0000001,-8.25,0,t.start),point(1,-8,15,t.start+1000),
              point(2,180,0,t.start+180000),point(Double.NaN,5,9,t.start+180001),point(-90,0,9,t.start+200000));
        Document doc=parse(gpx(t,pts)); String ns="http://www.topografix.com/GPX/1/1";
        eq(ns,doc.getDocumentElement().getNamespaceURI()); eq("1.1",doc.getDocumentElement().getAttribute("version"));
        eq("Teste & <letras>\r\n\uFFFD\uFFFD 🧭",doc.getElementsByTagNameNS(ns,"desc").item(0).getTextContent());
        NodeList seg=doc.getElementsByTagNameNS(ns,"trkseg"),p=doc.getElementsByTagNameNS(ns,"trkpt");
        eq(3,seg.getLength()); eq(4,p.getLength()); eq(2,((Element)seg.item(0)).getElementsByTagNameNS(ns,"trkpt").getLength());
        eq("0.0000001",((Element)p.item(0)).getAttribute("lat")); eq("-180",((Element)p.item(2)).getAttribute("lon"));
        eq("2026-07-01T00:00:01.123Z",((Element)p.item(1)).getTextContent());
        t.note=null; Document empty=parse(gpx(t,Collections.emptyList())); eq(0,empty.getElementsByTagNameNS(ns,"trkpt").getLength());
        eq(0,empty.getElementsByTagNameNS(ns,"trkseg").getLength()); eq(0,empty.getElementsByTagNameNS(ns,"desc").getLength());
        System.out.println("PASS: CSV + GPX serializers ("+checks+" assertions, synthetic data, host JVM)");
    }
}
