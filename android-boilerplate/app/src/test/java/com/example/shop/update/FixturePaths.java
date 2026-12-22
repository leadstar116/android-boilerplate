package com.example.shop.update;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Finds the one checked-in shared fixture from Gradle's app cwd or a repository cwd. */
final class FixturePaths {
    private FixturePaths(){}
    static Path find(String relative){
        Path start=Paths.get("").toAbsolutePath().normalize(),base=start;
        for(int depth=0;depth<8&&base!=null;depth++,base=base.getParent()){
            Path found=base.resolve(relative);
            if(Files.isRegularFile(found))return found;
        }
        throw new IllegalStateException("Fixture missing: "+relative+" (searched parents of "+start+")");
    }
}
