import com.example.shop.network.ApiClient;
import com.example.shop.update.legacy.LegacyScreenManifest;
import java.io.File;

/** Frozen e713816 parser consumes actual legacy HTTP bytes before and after a compatible publication. */
public final class RemoteLegacyWireProbe {
    private static void publish(String node,String database,String file) throws Exception {
        Process process=new ProcessBuilder(node,"server/tools/screens-cli.js","publish","--variant","v1",
            "--file",file,"--db",database).directory(new File(".")).inheritIO().start();
        if(process.waitFor()!=0)throw new IllegalStateException("Legacy publication failed");
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=4)throw new IllegalArgumentException("baseUrl nodeBinary database candidateFile");
        try(ApiClient api=new ApiClient(args[0])){
            ApiClient.Response baseline=api.request("GET","/api/v1/screens",null,null,null);
            if(baseline.status!=200||LegacyScreenManifest.parse(baseline.raw).pages.isEmpty())
                throw new IllegalStateException("Frozen parser rejected baseline");
            ApiClient.Response conditional=api.request("GET","/api/v1/screens",null,null,baseline.etag);
            if(conditional.status!=304)throw new IllegalStateException("Legacy conditional GET failed");
            publish(args[1],args[2],args[3]);
            ApiClient.Response changed=api.request("GET","/api/v1/screens",null,null,baseline.etag);
            if(changed.status!=200||changed.etag.equals(baseline.etag)||
                LegacyScreenManifest.parse(changed.raw).pages.isEmpty())
                throw new IllegalStateException("Frozen parser rejected published v1 bytes");
            System.out.println("PASS: frozen e713816 parser consumed baseline, 304 and compatible published v1 HTTP response");
        }
    }
}
