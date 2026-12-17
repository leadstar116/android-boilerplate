package com.example.shop.data;

import org.json.JSONObject;

/** Encrypted local session boundary; the stored preference format is unchanged. */
public interface SessionAccess {
    final class Read {
        public enum Kind { MISSING, PRESENT, EXPIRED }
        public final Kind kind;
        public final JSONObject session;
        private Read(Kind kind,JSONObject session){this.kind=kind;this.session=session;}
        public static Read missing(){return new Read(Kind.MISSING,null);}
        public static Read present(JSONObject session){return new Read(Kind.PRESENT,session);}
        public static Read expired(){return new Read(Kind.EXPIRED,null);}
    }
    Read read() throws Exception;
    void save(JSONObject session) throws Exception;
    void clear() throws Exception;
}
