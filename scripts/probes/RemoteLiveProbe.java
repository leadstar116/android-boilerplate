import com.example.shop.network.ApiClient;
import com.example.shop.update.ScreenManifest;
import java.io.File;

/** One unchanged JVM client instance reads baseline, a new page and a rollback over the live API. */
public final class RemoteLiveProbe {
    private static void operator(String node,String database,String... arguments) throws Exception {
        java.util.List<String> command=new java.util.ArrayList<>();
        command.add(node);command.add("server/tools/screens-cli.js");
        java.util.Collections.addAll(command,arguments);command.add("--db");command.add(database);
        Process process=new ProcessBuilder(command).directory(new File(".")).inheritIO().start();
        if(process.waitFor()!=0)throw new IllegalStateException("Operator command failed");
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=4)throw new IllegalArgumentException("baseUrl nodeBinary database candidateFile");
        String path="/api/v1/screens/v2?capabilities=core-v1";
        try(ApiClient api=new ApiClient(args[0])){
            ApiClient.Response baseline=api.request("GET",path,null,null,null);
            ScreenManifest first=ScreenManifest.parseModern(baseline.raw);
            if(baseline.status!=200||first.pages.containsKey("ideas"))throw new IllegalStateException("Invalid baseline");
            String oldId=baseline.revisionId;
            operator(args[1],args[2],"publish","--variant","v2/core-v1","--file",args[3]);
            ApiClient.Response added=api.request("GET",path,null,null,baseline.etag);
            ScreenManifest second=ScreenManifest.parseModern(added.raw);
            if(added.status!=200||!second.pages.containsKey("ideas")||
                Long.parseLong(added.generation)<=Long.parseLong(baseline.generation))throw new IllegalStateException("New page missing");
            operator(args[1],args[2],"rollback","--variant","v2/core-v1","--revision-id",oldId,
                "--expected-digest",baseline.digest);
            ApiClient.Response restored=api.request("GET",path,null,null,added.etag);
            ScreenManifest third=ScreenManifest.parseModern(restored.raw);
            if(restored.status!=200||third.pages.containsKey("ideas")||
                Long.parseLong(restored.generation)<=Long.parseLong(added.generation))throw new IllegalStateException("Rollback missing");
            System.out.println("PASS: same JVM parser and transport observed baseline, new logical page, and higher-generation rollback");
        }
    }
}
