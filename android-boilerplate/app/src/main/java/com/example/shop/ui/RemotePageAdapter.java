package com.example.shop.ui;

import android.view.ViewGroup;
import android.widget.Button;
import androidx.recyclerview.widget.RecyclerView;
import com.example.shop.update.ScreenManifest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Recycles directory rows; a 100-page manifest never creates 100 Button views. */
final class RemotePageAdapter extends RecyclerView.Adapter<RemotePageAdapter.Holder> {
    private final AppActivity host;private final AppNavigator navigator;
    private final List<ScreenManifest.Page> pages=new ArrayList<>();
    RemotePageAdapter(AppActivity host,AppNavigator navigator){this.host=host;this.navigator=navigator;setHasStableIds(true);}
    @Override public long getItemId(int position){
        long hash=0xcbf29ce484222325L;
        String id=pages.get(position).id;
        for(int i=0;i<id.length();i++)hash=(hash^id.charAt(i))*0x100000001b3L;
        return hash;
    }
    @Override public int getItemCount(){return pages.size();}
    void submit(Collection<ScreenManifest.Page> updated){
        List<ScreenManifest.Page> incoming=new ArrayList<>(updated);
        int common=0;while(common<pages.size()&&common<incoming.size()&&pages.get(common).id.equals(incoming.get(common).id))common++;
        for(int i=0;i<common;i++)if(!pages.get(i).title.equals(incoming.get(i).title)){pages.set(i,incoming.get(i));notifyItemChanged(i);}
        int removed=pages.size()-common;if(removed>0){pages.subList(common,pages.size()).clear();notifyItemRangeRemoved(common,removed);}
        int added=incoming.size()-common;if(added>0){pages.addAll(incoming.subList(common,incoming.size()));notifyItemRangeInserted(common,added);}
    }
    @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
        Button button=host.button("",true,()->{});
        RecyclerView.LayoutParams params=new RecyclerView.LayoutParams(-1,host.dp(56));params.bottomMargin=host.dp(10);
        button.setLayoutParams(params);return new Holder(button);
    }
    @Override public void onBindViewHolder(Holder holder,int position){
        ScreenManifest.Page page=pages.get(position);holder.button.setText(page.title);
        holder.button.setOnClickListener(v->navigator.screen(page.id));
    }
    @Override public void onViewRecycled(Holder holder){holder.button.setOnClickListener(null);super.onViewRecycled(holder);}
    static final class Holder extends RecyclerView.ViewHolder {
        final Button button;Holder(Button button){super(button);this.button=button;}
    }
}
