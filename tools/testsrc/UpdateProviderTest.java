import android.content.*;import android.net.Uri;import android.os.ParcelFileDescriptor;import android.database.Cursor;import io.ql.little.core.*;import java.io.*;import java.nio.file.*;
/** ART only: inject synthetic cache context, no installed app, provider registration, URI grant or installer. */
public final class UpdateProviderTest {
 static int checks;interface Test{void run()throws Exception;}static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}static void reject(Test t)throws Exception{boolean fail=false;try{t.run();}catch(Exception e){fail=true;}ok(fail,"reject invalid provider request");}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"little-provider-test-").toRealPath();Context ctx=new ContextWrapper(null){public File getCacheDir(){return root.toFile();}public String getPackageName(){return "io.ql.little";}};
  UpdateProvider provider=new UpdateProvider();java.lang.reflect.Field c=ContentProvider.class.getDeclaredField("mContext");c.setAccessible(true);c.set(provider,ctx);
  try{File dir=UpdateCache.directory(root.toFile());File apk=UpdateCache.resolve(dir,"little-1.apk");Files.write(apk.toPath(),new byte[]{1,2,3});Uri good=Uri.parse("content://io.ql.little.updates/little-1.apk");
   try(ParcelFileDescriptor f=provider.openFile(good,"r")){ok(f.getStatSize()==3,"read-only descriptor reads only synthetic bytes");}
   try(Cursor q=provider.query(good,null,null,null,null)){ok(q.moveToFirst()&&q.getString(0).equals("little-1.apk")&&q.getLong(1)==3,"safe name/size metadata");}
   for(String mode:new String[]{"w","rw","wa","rwt",null})reject(()->provider.openFile(good,mode));
   for(String value:new String[]{"file:///little-1.apk","content://evil/little-1.apk","content://io.ql.little.updates/little-1.apk?x=1","content://io.ql.little.updates/little-1.apk#f","content://io.ql.little.updates/../little-1.apk","content://io.ql.little.updates/%2E%2E%2Flittle-1.apk","content://io.ql.little.updates/little-1.apk/child","content://io.ql.little.updates/little-1.apk.part.apk","content://io.ql.little.updates/notes.txt","content://io.ql.little.updates/little-2.apk"}){Uri u=Uri.parse(value);reject(()->provider.openFile(u,"r"));ok(provider.query(u,null,null,null,null)==null,"invalid query not exposed");}
   reject(()->provider.insert(good,new ContentValues()));reject(()->provider.update(good,new ContentValues(),null,null));reject(()->provider.delete(good,null,null));
   Path out=root.resolve("outside.txt");Files.write(out,new byte[]{8});Path link=dir.toPath().resolve("little-2.apk");Files.createSymbolicLink(link,out);reject(()->provider.openFile(Uri.parse("content://io.ql.little.updates/little-2.apk"),"r"));
   Path internal=dir.toPath().resolve("little-3.apk");Files.createSymbolicLink(internal,apk.toPath());reject(()->provider.openFile(Uri.parse("content://io.ql.little.updates/little-3.apk"),"r"));
   ok(Files.readAllBytes(out)[0]==8&&apk.length()==3,"unrelated and APK bytes unchanged");
  }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){for(Path p:(Iterable<Path>)paths.sorted(java.util.Comparator.reverseOrder())::iterator)Files.delete(p);}}
  System.out.println("UpdateProviderTest: "+checks+" checks passed; isolated ART cache/provider, no registration/grants/install/VPN");
 }
}
