import java.math.BigDecimal;
public class GeometryTest {
    static BigDecimal n(String s) { return new BigDecimal(s); }
    static void hit(String x, String y, String r, boolean expected) {
        if (Main.isHit(n(x), n(y), n(r)) != expected) throw new AssertionError(x+","+y+","+r);
    }
    static void invalid(String x, String y, String r) {
        try { Main.validate(n(x), n(y), n(r)); }
        catch (IllegalArgumentException e) { return; }
        throw new AssertionError("accepted invalid: "+x+","+y+","+r);
    }
    public static void main(String[] args) {
        hit("0","0","2",true); hit("0","2","2",true); hit("2","0","2",true);
        hit("1","1","2",true); hit("2","0.1","2",false);
        hit("-2","0","2",true); hit("-1","0.5","2",true); hit("-1","0.50001","2",false);
        hit("-3","0","2",false); hit("1","-2","2",true); hit("1","-2.00001","2",false);
        hit("2","-1","2",false); hit("-1","-1","2",false); hit("0","-2","2",true);
        invalid("1.5","0","2"); invalid("6","0","2"); invalid("0","-3","2"); invalid("0","5","2"); invalid("0","0","2.1");
        Main.validate(n("-3"),n("-2.99999999999999999999999"),n("1.5"));
        Main.validate(n("5"),n("4.99999999999999999999999"),n("3"));
        System.out.println("Geometry and validation OK");
    }
}
