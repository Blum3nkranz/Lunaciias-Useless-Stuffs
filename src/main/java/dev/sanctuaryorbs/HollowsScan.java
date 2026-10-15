package dev.sanctuaryorbs;

import java.util.*;
import static dev.sanctuaryorbs.HollowsPatterns.*;

/** One cursor per chunk, not millions of queued block positions. Called exclusively on client ticks. */
public final class HollowsScan {
    public interface World extends View {
        boolean loaded(int chunkX,int chunkZ);
        /** False only if this loaded section's palette lacks every possible anchor block. */
        default boolean mayContain(Type type,Pos p){return true;}
    }
    public enum Status { SCANNING,WAITING,NOT_FOUND,FOUND }
    private final List<Job> jobs=new ArrayList<>();
    private final ArrayDeque<Job> ready=new ArrayDeque<>();
    private final Set<Long> changed=new HashSet<>();
    private Pos origin=new Pos(512,100,512);
    private boolean rebuild=true;
    private final Set<Type> enabled=EnumSet.noneOf(Type.class);
    private final Map<Type,Pos> found=new EnumMap<>(Type.class);
    private int clock;
    private int statusClock=-1;
    private final Map<Type,Status> statuses=new EnumMap<>(Type.class);
    private static final class Job {
        final Type type;final Region region;final int cx,cz,x0,z0,y0,nx,nz,ny;
        int cursor,after;boolean missing,waiting,done,dirty;
        Job(Type t,Region r,int cx,int cz){
            type=t;region=r;this.cx=cx;this.cz=cz;
            x0=align(Math.max(ALL.x0(),Math.max(r.x0(),cx*16)),r.x0(),t.stepXZ());
            z0=align(Math.max(ALL.z0(),Math.max(r.z0(),cz*16)),r.z0(),t.stepXZ());
            y0=align(Math.max(ALL.y0(),Math.max(r.y0(),t.minY)),r.y0(),t.stepY());
            nx=HollowsScan.size(x0,Math.min(ALL.x1(),Math.min(r.x1(),cx*16+15)),t.stepXZ());
            nz=HollowsScan.size(z0,Math.min(ALL.z1(),Math.min(r.z1(),cz*16+15)),t.stepXZ());
            ny=HollowsScan.size(y0,Math.min(ALL.y1(),Math.min(r.y1(),t.maxY)),t.stepY());
        }
        Pos current(){return new Pos(x0+(cursor%nx)*type.stepXZ(),y0+(cursor/(nx*nz))*type.stepY(),z0+((cursor/nx)%nz)*type.stepXZ());}
        int size(){return nx*nz*ny;}
        void skipSection(int y){int layer=(align(((y>>4)+1)*16,y0,type.stepY())-y0)/type.stepY();cursor=Math.min(size(),layer*nx*nz);}
        void reset(){cursor=after=0;missing=waiting=done=dirty=false;}
    }
    private static int size(int start,int end,int step){return end<start?0:(end-start)/step+1;}
    private static int align(int n,int origin,int step){return n+Math.floorMod(origin-n,step);}
    public void update(Set<Type> requested,Pos origin){
        this.origin=origin;if(enabled.equals(requested))return;
        statusClock=-1;
        rebuild=true;ready.clear();
        found.keySet().removeIf(t->!requested.contains(t));jobs.removeIf(j->!requested.contains(j.type));enabled.retainAll(requested);
        var added=new ArrayList<Job>();
        for(Type t:requested)if(enabled.add(t))for(Region r:t.regions())
            for(int cx=Math.max(ALL.x0(),r.x0())>>4;cx<=Math.min(ALL.x1(),r.x1())>>4;cx++)
                for(int cz=Math.max(ALL.z0(),r.z0())>>4;cz<=Math.min(ALL.z1(),r.z1())>>4;cz++){
                    var job=new Job(t,r,cx,cz);if(job.size()>0)added.add(job);
                }
        added.sort(Comparator.comparingLong(j->(long)(j.cx*16-origin.x())*(j.cx*16-origin.x())+(long)(j.cz*16-origin.z())*(j.cz*16-origin.z())));
        jobs.addAll(added);
    }
    public void tick(World world,int maxCandidates,long maxNanos){
        clock++;statusClock=-1;
        if(!changed.isEmpty()){
            for(var j:jobs)if(!found.containsKey(j.type)&&changed.contains(chunkKey(j.cx,j.cz))){
                // Finish the current pass even while mining keeps updating the chunk.
                if(j.done)j.reset();else j.dirty=true;
            }
            changed.clear();rebuild=true;
        }
        if(rebuild||clock%20==1){
            ready.clear();var candidates=new ArrayList<Job>();
            for(var j:jobs)if(!found.containsKey(j.type)&&!j.done){j.waiting=!world.loaded(j.cx,j.cz);if(!j.waiting&&j.after<=clock)candidates.add(j);}
            candidates.sort(Comparator.comparingLong(j->(long)(j.cx*16-origin.x())*(j.cx*16-origin.x())+(long)(j.cz*16-origin.z())*(j.cz*16-origin.z())));
            ready.addAll(candidates);rebuild=false;
        }
        long end=System.nanoTime()+maxNanos;int remaining=maxCandidates,visits=ready.size();
        while(remaining>0&&visits-->0&&!ready.isEmpty()&&System.nanoTime()<end){
            Job j=ready.removeFirst();if(found.containsKey(j.type)||j.done)continue;
            if(!world.loaded(j.cx,j.cz)){j.waiting=true;continue;}
            int batch=Math.min(1024,remaining);
            while(batch-->0&&j.cursor<j.size()&&System.nanoTime()<end){
                Pos p=j.current();remaining--;
                if(!world.mayContain(j.type,p)){j.skipSection(p.y());continue;}
                j.cursor++;
                if(!j.type.candidate(j.region,p))continue;
                var result=match(j.type,world,p);
                if(result.state()==State.MATCH){found.put(j.type,result.position());break;}
                if(result.state()==State.UNLOADED)j.missing=true;
            }
            if(found.containsKey(j.type))continue;
            if(j.cursor<j.size())ready.addLast(j);
            else if(j.missing||j.dirty){boolean wait=j.missing;j.reset();j.after=wait?clock+20:0;if(!wait)ready.addLast(j);}
            else j.done=true;
        }
    }
    private static long chunkKey(int x,int z){return (long)x<<32|(z&0xffffffffL);}
    /** Recheck this chunk and neighbours used by cross-border source patterns. */
    public void chunkChanged(int x,int z){for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)changed.add(chunkKey(x+dx,z+dz));}
    public Map<Type,Pos> results(){return Collections.unmodifiableMap(found);}
    public Status status(Type type){
        if(statusClock!=clock){
            statuses.clear();for(Job j:jobs)if(!j.done){if(!j.waiting&&j.after<=clock)statuses.put(j.type,Status.SCANNING);else statuses.putIfAbsent(j.type,Status.WAITING);}
            found.keySet().forEach(t->statuses.put(t,Status.FOUND));statusClock=clock;
        }
        return statuses.getOrDefault(type,Status.NOT_FOUND);
    }
    public void clear(){jobs.clear();ready.clear();changed.clear();enabled.clear();found.clear();clock=0;statusClock=-1;statuses.clear();rebuild=true;}
}
