package app.playerm.subai;
import java.nio.*; import java.nio.file.*; import java.util.*;
public class WsTest {
    static float[] rd(String f) throws Exception { FloatBuffer b=ByteBuffer.wrap(Files.readAllBytes(Path.of(f))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); float[] x=new float[b.remaining()]; b.get(x); return x; }
    public static void main(String[] a) throws Exception {
        float[] y=rd("y.f32"), m=rd("y.mel"); WhisperSeg.Mel mel=new WhisperSeg.Mel(); float[] o=mel.of(y,0,y.length);
        double d=0; for(int i=0;i<m.length;i++) d=Math.max(d,Math.abs(m[i]-o[i])); System.out.println("mel lệch nhiều nhất "+d);
        long t=System.nanoTime(); for(int i=0;i<10;i++) mel.of(y,0,y.length); System.out.println("mel "+(System.nanoTime()-t)/10_000_000+" ms/30 giây");
        float[] x=rd("x.f32");
        for (int round=0; round<2; round++) {
            WhisperSeg w=new WhisperSeg(new java.io.File("fake.onnx")); 
            for (int rep=0; rep<2; rep++) {
                StringBuilder sb=new StringBuilder(); long prev=-1;
                for(int i=0;i+512<=x.length;i+=512){ w.accept(Arrays.copyOfRange(x,i,i+512)); if(w.settled()<prev) sb.append(" LÙI!"); prev=w.settled();
                    while(!w.empty()){ var s=w.front(); w.pop(); sb.append(String.format(" [%.2f-%.2f @%.0f]",s.getStart()/16000.0,(s.getStart()+s.getSamples().length)/16000.0,i/16000.0)); boolean same=true; for(int k=0;k<s.getSamples().length;k+=97) same&=s.getSamples()[k]==x[(int)s.getStart()+k]; if(!same) sb.append("SAI TIẾNG"); } }
                w.flush(); while(!w.empty()){ var s=w.front(); w.pop(); sb.append(String.format(" [%.2f-%.2f cuối]",s.getStart()/16000.0,(s.getStart()+s.getSamples().length)/16000.0)); }
                System.out.println(sb); w.reset();
            }
            w.release();
        }
        String[][] c={{"ああああああ","ああ"},{"はい、はい、はい、はい、はい。","はい、はい。"},{"はい、はい、はい。","はい、はい、はい。"},{"no no no no no","no no"},{"No, no, no!","No, no, no!"},{"ハッハッハッハッハッ","ハッハッ"},
            {"あ゛あ゛あ゛あ゛あ゛","あ゛あ゛"},{"あ〜〜〜〜〜","あ〜〜"},{"100000000 đồng","100000000 đồng"},{"5 5 5 5 5","5 5 5 5 5"},{"一一一一一","一一一一一"},{"Aaaaaaaah!","Aaaah!"},{"I love you I love you I love you I love you, okay?","I love you I love you, okay?"},
            {"ゆーちゃん、ゆーちゃん、ゆーちゃん、ゆーちゃん、どこ？","ゆーちゃん、ゆーちゃん、どこ？"},{"하하하하하","하하"},{"The ship will arrive tonight.","The ship will arrive tonight."},{"あ、あ、あ、あ、あ","あ、あ"},{"いやいや、いやいや、いやいや、いやいや、いやいや","いやいや、いやいや"},{"いやいやいや","いやいやいや"},{"ha ha ha ha ha ha","ha ha"},{"Đi đi đi đi đi","Đi đi"},{"哈哈哈哈哈","哈哈"},{"","" },{"気持ちいい、いい、いい","気持ちいい、いい、いい"},{"そうそうそうそうそうだね","そうそうだね"},{"What?????","What??"}};
        int bad=0; for(String[] p:c){ String r=Repeats.tidy(p[0]); if(!r.equals(p[1])){ bad++; System.out.println("  "+p[0]+" → "+r+"   (đợi "+p[1]+")"); } } System.out.println("dọn lặp: "+(c.length-bad)+"/"+c.length);
        String big="あい".repeat(3000); long q=System.nanoTime(); Repeats.tidy("a b c d e f ".repeat(1)+big); System.out.println("dài 6000 chữ: "+(System.nanoTime()-q)/1000000+" ms");
    }
}
