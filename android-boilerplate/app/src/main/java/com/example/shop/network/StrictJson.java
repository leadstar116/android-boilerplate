package com.example.shop.network;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bounded RFC 8259 parser before endpoint validators see a response. */
public final class StrictJson {
    private static final int MAX_DEPTH=64,MAX_VALUES=100_000;
    private final String text;
    private final int maxDepth,maxValues;
    private int index,values;
    private StrictJson(String text,int maxDepth,int maxValues){this.text=text;this.maxDepth=maxDepth;this.maxValues=maxValues;}
    public static JSONObject object(String text) throws NetworkFailure {return object(text,MAX_DEPTH,MAX_VALUES);}
    public static JSONObject object(String text,int maxDepth,int maxValues) throws NetworkFailure {
        if(maxDepth<1||maxDepth>MAX_DEPTH||maxValues<1||maxValues>MAX_VALUES)throw new IllegalArgumentException("Invalid JSON limits");
        StrictJson parser=new StrictJson(text,maxDepth,maxValues);
        Object value=parser.value(0);parser.whitespace();
        if(!(value instanceof JSONObject)||parser.index!=text.length())throw parser.invalid();
        return (JSONObject)value;
    }
    private NetworkFailure invalid(){return new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Invalid JSON response");}
    private void whitespace(){while(index<text.length()){
        char c=text.charAt(index);if(c==' '||c=='\t'||c=='\r'||c=='\n')index++;else break;
    }}
    private char next(){return index<text.length()?text.charAt(index):0;}
    private void expect(char c) throws NetworkFailure {if(next()!=c)throw invalid();index++;}
    private Object value(int depth) throws NetworkFailure {
        if(depth>maxDepth||++values>maxValues)throw invalid();
        whitespace();char c=next();
        if(c=='{')return objectValue(depth);
        if(c=='[')return arrayValue(depth);
        if(c=='"')return string();
        if(c=='t'){literal("true");return Boolean.TRUE;}
        if(c=='f'){literal("false");return Boolean.FALSE;}
        if(c=='n'){literal("null");return JSONObject.NULL;}
        if(c=='-'||c>='0'&&c<='9')return number();
        throw invalid();
    }
    private JSONObject objectValue(int depth) throws NetworkFailure {
        expect('{');JSONObject result=new JSONObject();Set<String> keys=new HashSet<>();whitespace();
        if(next()=='}'){index++;return result;}
        while(true){
            if(next()!='"')throw invalid();
            String key=string();if(!keys.add(key))throw invalid();
            whitespace();expect(':');Object value=value(depth+1);
            try{result.put(key,value);}catch(Exception error){throw invalid();}
            whitespace();char separator=next();
            if(separator=='}'){index++;return result;}
            if(separator!=',')throw invalid();index++;whitespace();
            if(next()=='}')throw invalid();
        }
    }
    private JSONArray arrayValue(int depth) throws NetworkFailure {
        expect('[');JSONArray result=new JSONArray();whitespace();
        if(next()==']'){index++;return result;}
        while(true){
            Object value=value(depth+1);result.put(value);whitespace();char separator=next();
            if(separator==']'){index++;return result;}
            if(separator!=',')throw invalid();index++;whitespace();
            if(next()==']')throw invalid();
        }
    }
    private String string() throws NetworkFailure {
        expect('"');StringBuilder out=new StringBuilder();
        while(index<text.length()){
            char c=text.charAt(index++);
            if(c=='"'){
                String result=out.toString();
                for(int i=0;i<result.length();i++){
                    char unit=result.charAt(i);
                    if(Character.isHighSurrogate(unit)){
                        if(++i>=result.length()||!Character.isLowSurrogate(result.charAt(i)))throw invalid();
                    }else if(Character.isLowSurrogate(unit))throw invalid();
                }
                return result;
            }
            if(c<0x20)throw invalid();
            if(c!='\\'){out.append(c);continue;}
            if(index>=text.length())throw invalid();
            char escaped=text.charAt(index++);
            switch(escaped){
                case '"':out.append('"');break;
                case '\\':out.append('\\');break;
                case '/':out.append('/');break;
                case 'b':out.append('\b');break;
                case 'f':out.append('\f');break;
                case 'n':out.append('\n');break;
                case 'r':out.append('\r');break;
                case 't':out.append('\t');break;
                case 'u':
                    if(index+4>text.length())throw invalid();
                    int code=0;
                    for(int i=0;i<4;i++){
                        char hex=text.charAt(index++);
                        int digit=hex>='0'&&hex<='9'?hex-'0':hex>='a'&&hex<='f'?hex-'a'+10:
                            hex>='A'&&hex<='F'?hex-'A'+10:-1;
                        if(digit<0)throw invalid();code=(code<<4)|digit;
                    }
                    out.append((char)code);break;
                default:throw invalid();
            }
        }
        throw invalid();
    }
    private void literal(String expected) throws NetworkFailure {
        if(!text.startsWith(expected,index))throw invalid();index+=expected.length();
    }
    private Object number() throws NetworkFailure {
        int start=index;if(next()=='-')index++;
        if(next()=='0'){index++;if(next()>='0'&&next()<='9')throw invalid();}
        else {if(next()<'1'||next()>'9')throw invalid();do{index++;}while(next()>='0'&&next()<='9');}
        boolean decimal=false;
        if(next()=='.'){
            decimal=true;index++;if(next()<'0'||next()>'9')throw invalid();
            do{index++;}while(next()>='0'&&next()<='9');
        }
        if(next()=='e'||next()=='E'){
            decimal=true;index++;if(next()=='+'||next()=='-')index++;
            if(next()<'0'||next()>'9')throw invalid();
            do{index++;}while(next()>='0'&&next()<='9');
        }
        String raw=text.substring(start,index);
        if(raw.length()>1_024)throw invalid();
        try{
            if(decimal){BigDecimal value=new BigDecimal(raw);if(value.scale() < -10_000||value.scale()>10_000)throw invalid();return value;}
            BigInteger value=new BigInteger(raw);
            return value.bitLength()<=63?value.longValue():value;
        }catch(NumberFormatException error){throw invalid();}
    }
}
