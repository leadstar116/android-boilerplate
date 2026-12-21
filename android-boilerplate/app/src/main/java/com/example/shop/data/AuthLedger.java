package com.example.shop.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

/** One transactional local authentication record. Implementations must durably commit or throw. */
public interface AuthLedger {
    final class Pending {
        public final String token;
        public final long expiresAt,nextDue;
        public final int attempts;
        public Pending(String token,long expiresAt,int attempts,long nextDue){
            this.token=token;this.expiresAt=expiresAt;this.attempts=attempts;this.nextDue=nextDue;
        }
    }
    final class State {
        public final long generation;
        public final JSONObject active;
        public final List<Pending> pending;
        public State(long generation,JSONObject active,List<Pending> pending){
            this.generation=generation;this.active=active;
            this.pending=Collections.unmodifiableList(new ArrayList<>(pending));
        }
        public static State empty(){return new State(0,null,Collections.emptyList());}
    }
    State read() throws Exception;
    /** Compare and commit the whole encrypted record. A mismatch returns false without writing. */
    boolean commit(long expectedGeneration,State next) throws Exception;
    /** Explicit destructive recovery only. Callers must explain lost pending revocations and TTL. */
    void reset() throws Exception;
}
