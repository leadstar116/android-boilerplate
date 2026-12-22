package com.example.shop.data;

import android.content.Context;
import android.util.AtomicFile;
import com.example.shop.update.RemoteCache;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;

/** Each generation is a separate Android AtomicFile; a failed write leaves the other slot usable. */
final class RemoteCacheFiles implements RemoteCache.Store {
    private final AtomicFile[] slots;
    RemoteCacheFiles(Context context){
        File directory=context.getFilesDir();
        slots=new AtomicFile[]{new AtomicFile(new File(directory,"screens-v2-0.json")),
            new AtomicFile(new File(directory,"screens-v2-1.json"))};
    }
    @Override public byte[] read(int slot) throws Exception {
        try{return slots[slot].readFully();}catch(FileNotFoundException missing){return null;}
    }
    @Override public void write(int slot,byte[] bytes) throws Exception {
        AtomicFile file=slots[slot];FileOutputStream output=null;
        try{output=file.startWrite();output.write(bytes);file.finishWrite(output);}
        catch(Exception error){if(output!=null)file.failWrite(output);throw error;}
    }
}
