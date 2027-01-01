package dev.nthings.tessera.internal.dom;

import java.util.function.Consumer;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Native storage and transfer of typed arrays. No dependency on a particular renderer.
public final class NumericDom {
  private NumericDom() {}

  @JS.Coerce
  @JS("return Object.create(null);")
  public static native JSObject fields();

  @JS.Coerce
  @JS(
      args = {"fields", "name"},
      value = "return Object.hasOwn(fields,name) ? fields[name] : null;")
  public static native @Nullable JSObject field(JSObject fields, String name);

  @JS.Coerce
  @JS(
      args = {"previous", "name", "wide"},
      value =
          """
          const Type=wide?Float64Array:Float32Array;
          if(previous && Object.hasOwn(previous,name) && previous[name] instanceof Type)
            return new Type(previous[name].buffer);
          return new Type(0);
          """)
  public static native JSObject storage(@Nullable JSObject previous, String name, boolean wide);

  @JS.Coerce
  @JS(
      args = {"array", "capacity"},
      value =
          """
          const next=new array.constructor(capacity);
          next.set(array);
          return next;
          """)
  public static native JSObject grow(JSObject array, int capacity);

  @JS.Coerce
  @JS(
      args = {"array", "index", "words"},
      value =
          """
          const bytes=array.BYTES_PER_ELEMENT;
          const out=new Uint16Array(array.buffer,index*bytes,words.length);
          const little=new Uint8Array(Uint16Array.of(1).buffer)[0]===1;
          // Words arrive low to high. On a big-endian host reverse each value separately.
          const mask=little?0:bytes/2-1;
          for(let i=0;i<words.length;i++) out[i^mask]=words.charCodeAt(i);
          """)
  public static native void write(JSObject array, int index, String words);

  @JS.Coerce
  @JS(
      args = {"array", "i"},
      value = "return array[i];")
  public static native double read(JSObject array, int i);

  @JS.Coerce
  @JS(
      args = {"array", "size"},
      value = "return array.length===size ? array : array.subarray(0,size);")
  public static native JSObject view(JSObject array, int size);

  @JS.Coerce
  @JS(
      args = {"fields", "name", "values"},
      value = "fields[name]=values;")
  public static native void put(JSObject fields, String name, JSObject values);

  @JS.Coerce
  @JS(
      """
      const key=Symbol.for('dev.nthings.tessera.numeric');
      return globalThis[key]=(globalThis[key]??0)+1;
      """)
  public static native int group();

  @JS.Coerce
  @JS(
      args = {"worker", "group", "batch", "index", "partitions", "steps", "fields", "previous"},
      value =
          """
          const recycle=previous??{};
          worker.postMessage({tessera:'numeric',group,batch,index,partitions,steps,fields,recycle},
            Object.values(recycle).map(a=>a.buffer));
          """)
  public static native void send(
      JSObject worker,
      int group,
      int batch,
      int index,
      int partitions,
      int steps,
      JSObject fields,
      @Nullable JSObject previous);

  @JS.Coerce
  @JS(
      args = {"packet", "group", "batch", "index", "partitions", "steps"},
      value =
          """
          const fields=packet?.fields;
          if(packet?.tessera!=='numeric'||packet.group!==group||packet.batch!==batch||
             packet.index!==index||packet.partitions!==partitions||packet.steps!==steps||
             fields===null||typeof fields!=='object'||Array.isArray(fields))return false;
          const seen=new Set();
          for(const a of Object.values(fields)){
            if(!(a instanceof Float32Array || a instanceof Float64Array) ||
               !(a.buffer instanceof ArrayBuffer) || seen.has(a.buffer))return false;
            seen.add(a.buffer);
          }
          return true;
          """)
  public static native boolean matches(
      JSObject packet, int group, int batch, int index, int partitions, int steps);

  @JS.Coerce
  @JS(
      args = {"callback"},
      value =
          """
          if(typeof DedicatedWorkerGlobalScope==='undefined'||!(self instanceof DedicatedWorkerGlobalScope))
            throw Error("A dedicated worker is required");
          self.onmessage=({data})=>{
            if(data?.tessera!=='numeric')throw Error("Expected a numerical batch");
            data.started=performance.now();
            callback(data);
          };
          """)
  public static native void listen(Consumer<JSObject> callback);

  @JS.Coerce
  @JS(
      args = {"request", "fields"},
      value =
          """
          const {tessera,group,batch,index,partitions,steps,started}=request;
          const elapsedMs=performance.now()-started;
          self.postMessage({tessera,group,batch,index,partitions,steps,elapsedMs,fields},
            Object.values(fields).map(a=>a.buffer));
          """)
  public static native void reply(JSObject request, JSObject fields);

  @JS.Coerce
  @JS(
      args = {"message"},
      value = "self.reportError(new Error(message));")
  public static native void fail(String message);
}
