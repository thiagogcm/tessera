package dev.nthings.tessera.internal.dom;

import java.util.function.Consumer;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// The particle backend is reachable only from pages that draw particles. Each plot keeps its own
/// world-space history so that even a loss of the graphics context need not erase a trail.
public final class ParticleDom {
  private ParticleDom() {}

  @JS.Coerce
  @JS(
      args = {"coords", "size", "width", "rows", "partial"},
      value =
          """
          for (let i = 0; i < coords.length; i++)
            if (!Number.isFinite(Math.fround(coords[i]))) return null;
          return {size,width,rows,partial,coords};
          """)
  public static native @Nullable JSObject frame(
      JSObject coords, int size, int width, int rows, boolean partial);

  @JS.Coerce
  @JS("return [];")
  public static native JSObject batch();

  @JS.Coerce
  @JS(
      args = {"batch", "packet"},
      value =
          """
          const first=batch[0];
          if (first && (first.rows!==packet.rows || first.size!==packet.size ||
              first.width!==packet.width || first.partial!==packet.partial)) return false;
          batch.push(packet);
          return true;
          """)
  public static native boolean add(JSObject batch, JSObject packet);

  @JS.Coerce
  @JS(
      args = {"plot", "batch"},
      value = "plot.commit(batch);")
  public static native void commit(JSObject plot, JSObject batch);

  @JS.Coerce
  @JS(
      args = {"plot"},
      value = "plot.reset();")
  public static native void reset(JSObject plot);

  @JS.Coerce
  @JS(
      args = {"plot"},
      value =
          """
          plot.accelerated?.gl.getExtension("WEBGL_lose_context")?.loseContext();
          plot.paint=plot.canvas=null;
          """)
  public static native void dispose(JSObject plot);

  @JS.Coerce
  @JS(
      args = {"plot", "name"},
      value = "plot.save(name);")
  public static native void save(JSObject plot, String name);

  @JS.Coerce
  @JS(
      args = {"plot", "hex"},
      value = "plot.palette(hex);")
  public static native void palette(JSObject plot, String hex);

  @JS.Coerce
  @JS(
      args = {"plot", "x", "y", "z"},
      value = "plot.axis.set([x,y,z]);plot.fresh=true;")
  public static native void colorAxis(JSObject plot, double x, double y, double z);

  @JS.Coerce
  @JS(
      args = {"plot", "rgb", "paint"},
      value = "plot.background=rgb;plot.paint=paint;plot.backdrop=undefined;plot.fresh=true;")
  public static native void background(JSObject plot, int rgb, @Nullable Consumer<JSObject> paint);

  @JS.Coerce
  @JS(
      args = {"layer", "x", "y", "width", "height", "rgb", "opacity"},
      value =
          """
          const ctx=layer.ctx;
          ctx.globalAlpha=opacity;
          ctx.fillStyle="#" + rgb.toString(16).padStart(6, "0");
          ctx.fillRect(x,y,width,height);
          """)
  public static native void rectangle(
      JSObject layer, double x, double y, double width, double height, int rgb, double opacity);

  @JS.Coerce
  @JS(
      args = {"layer", "x", "y", "radius", "rgb", "opacity"},
      value =
          """
          const ctx=layer.ctx;
          const gradient=ctx.createRadialGradient(x,y,0,x,y,radius);
          const color="#" + rgb.toString(16).padStart(6, "0");
          gradient.addColorStop(0,color);
          gradient.addColorStop(1,color+"00");
          ctx.globalAlpha=opacity;
          ctx.fillStyle=gradient;
          ctx.fillRect(x-radius,y-radius,2*radius,2*radius);
          """)
  public static native void radial(
      JSObject layer, double x, double y, double radius, int rgb, double opacity);

  @JS.Coerce
  @JS(
      args = {"plot", "yaw", "pitch", "roll", "zoom", "segments"},
      value = "return plot.show(yaw,pitch,roll,zoom,segments);")
  public static native boolean draw(
      JSObject plot, double yaw, double pitch, double roll, double zoom, int segments);

  @JS.Coerce
  @JS(
      args = {"node", "capacity"},
      value =
          """
            const clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
            function shades(stops) {
              const rgb = stops.map((s) => [1, 3, 5].map((i) => parseInt(s.slice(i, i + 2), 16)));
              return Array.from({ length: 64 }, (_, i) => {
                const t = ((rgb.length - 1) * i) / 63,
                  j = Math.min(Math.floor(t), rgb.length - 2);
                return rgb[j].map((v, k) => Math.round(v + (rgb[j + 1][k] - v) * (t - j)));
              });
            }

            function flare(w, r) {
              const offsets = [],
                strengths = [];
              for (let y = -r; y <= r; y++)
                for (let x = -r; x <= r; x++) {
                  const distance = Math.sqrt(x * x + y * y) / r;
                  const light = Math.max(0, 1 - distance) ** 4 * 0.9;
                  if (light < 0.012) continue;
                  offsets.push(4 * (y * w + x));
                  strengths.push(light);
                }
              return { offsets: Int32Array.from(offsets), strengths: Float32Array.from(strengths) };
            }
            // Bilinear splatting conserves a sample's brightness at sub-pixel positions.
            function add(data, i, rgb, a) {
              data[i] += (rgb[0] * a + 0.5) | 0;
              data[i + 1] += (rgb[1] * a + 0.5) | 0;
              data[i + 2] += (rgb[2] * a + 0.5) | 0;
            }
            function stamp(data, w, h, x, y, rgb, energy) {
              if (x < 0 || y < 0 || x >= w - 1 || y >= h - 1) return;
              const ix = x | 0,
                iy = y | 0,
                u = x - ix,
                v = y - iy,
                i = (iy * w + ix) * 4;
              add(data, i, rgb, energy * (1 - u) * (1 - v));
              add(data, i + 4, rgb, energy * u * (1 - v));
              add(data, i + 4 * w, rgb, energy * (1 - u) * v);
              add(data, i + 4 * w + 4, rgb, energy * u * v);
            }

            // One instance per segment, one sprite per particle. The two endpoint
            // attributes are views of the same buffer, displaced by one history row.
            function program(gl, vertex, fragment) {
              const result = gl.createProgram();
              for (const [type, source] of [
                [gl.VERTEX_SHADER, vertex],
                [gl.FRAGMENT_SHADER, fragment],
              ]) {
                const shader = gl.createShader(type);
                gl.shaderSource(shader, "#version 300 es\\nprecision highp float;\\n" + source);
                gl.compileShader(shader);
                if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader));
                gl.attachShader(result, shader);
                gl.deleteShader(shader);
              }
              gl.linkProgram(result);
              if (!gl.getProgramParameter(result, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(result));
              return result;
            }

            // The CPU and GPU share a world-to-camera rotation, focal scale and color axis.
            function rotation(m, yaw, pitch, roll) {
              const cy = Math.cos(yaw), sy = Math.sin(yaw);
              const cp = Math.cos(pitch), sp = Math.sin(pitch);
              const cr = Math.cos(roll), sr = Math.sin(roll);
              m[0] = cr * cy + sr * sp * sy;
              m[1] = sr * cy - cr * sp * sy;
              m[2] = -cp * sy;
              m[3] = cr * sy - sr * sp * cy;
              m[4] = sr * sy + cr * sp * cy;
              m[5] = cp * cy;
              m[6] = sr * cp;
              m[7] = -cr * cp;
              m[8] = sp;
            }

            const projection = `
              uniform vec2 viewport;
              uniform vec3 ramp[64];
              uniform float density, gain, scale;
              uniform vec3 axis;
              uniform mat3 camera;
              uniform int strands;
              layout(location=0) in vec3 world;
              out vec3 tint;
              vec3 project(vec3 point) {
                vec3 p = camera*point;
                float k = scale/(1.-.115*clamp(p.z,-2.,2.));
                return vec3(viewport*.5+p.xy*k,clamp(.75+p.z*.38,.16,1.));
              }
              vec3 shade(vec3 point) {
                return ramp[int(clamp(32.+32.*dot(axis,point),0.,63.))];
              }
              vec4 clip(vec2 pixel) {
                vec2 unit=(pixel+0.5)/viewport;
                return vec4(unit.x*2.-1.,1.-unit.y*2.,0.,1.);
              }
            `;

            class Accelerated {
              static create() {
                if (typeof OffscreenCanvas === "undefined") return null;
                const gl = new OffscreenCanvas(1, 1).getContext("webgl2", {
                  alpha: false,
                  antialias: false,
                  depth: false,
                  failIfMajorPerformanceCaveat: true,
                });
                if (!gl) return null;
                const info = gl.getExtension("WEBGL_debug_renderer_info");
                if (
                  info &&
                  /swiftshader|llvmpipe|software rasterizer/i.test(gl.getParameter(info.UNMASKED_RENDERER_WEBGL))
                ) {
                  gl.getExtension("WEBGL_lose_context")?.loseContext();
                  return null;
                }
                try {
                  return new Accelerated(gl);
                } catch (error) {
                  console.warn("Canvas fallback", error);
                  return null;
                }
              }

              constructor(gl) {
                this.gl = gl;
                this.background = program(
                  gl,
                  `
                out vec2 uv;
                void main(){
                  vec2 p=vec2(gl_VertexID == 1 ? 2. : 0.,gl_VertexID == 2 ? 2. : 0.);
                  uv=vec2(p.x,1.-p.y);
                  gl_Position=vec4(2.*p-1.,0.,1.);
                }`,
                  `
                in vec2 uv;
                uniform sampler2D sky;
                out vec4 color;
                void main(){color=texture(sky,uv);}`,
                );
                this.lines = program(
                  gl,
                  projection +
                    `
                layout(location=1) in vec3 nextPoint;
                uniform float rows, offset;
                out float distanceFromLine;
                void main(){
                  vec3 a=project(world), b=project(nextPoint);
                  vec2 d=b.xy-a.xy;
                  float len=length(d);
                  vec2 normal=vec2(-d.y,d.x)/max(len,.0001);
                  float age=(offset+float(1+gl_InstanceID/strands))/rows;
                  float exposure=.12+.31*age+.5*pow(age,5.);
                  tint=shade(world)*a.z*gain*exposure;
                  distanceFromLine=(gl_VertexID%2==0 ? -1. : 1.)*9.*density;
                  vec2 pos=gl_VertexID<2?a.xy:b.xy;
                  gl_Position=clip(pos+normal*distanceFromLine);
                }`,
                  `
                in vec3 tint;
                in float distanceFromLine;
                uniform float density;
                out vec4 color;
                void main(){
                  float d=abs(distanceFromLine)/density;
                  float energy=max(0.,1.-d)+.095*exp(-.07*d*d);
                  color=vec4(tint*(energy/density),1.);
                }`,
                );
                this.points = program(
                  gl,
                  projection +
                    `
                out float radius, power, glow;
                void main(){
                  vec3 a=project(world);
                  bool head=gl_VertexID<strands;
                  radius=head?(a.z>.65?7.:4.):2.;
                  power=(head?3.2:1.3)*gain;
                  glow=head?.9:0.;
                  tint=shade(world)*a.z;
                  gl_Position=clip(a.xy);
                  gl_PointSize=2.*radius*density;
                }`,
                  `
                in vec3 tint;
                in float radius, power, glow;
                uniform float density;
                out vec4 color;
                void main(){
                  float r=length(gl_PointCoord*2.-1.);
                  float energy=power*max(0.,1.-r*radius)/density;
                  color=vec4(tint*(energy+glow*pow(max(0.,1.-r),4.)),1.);
                }`,
                );
                gl.bindTexture(gl.TEXTURE_2D, gl.createTexture());
                gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
                gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
                gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
                gl.blendFunc(gl.ONE, gl.ONE);
                this.rows = gl.getUniformLocation(this.lines, "rows");
                this.offset = gl.getUniformLocation(this.lines, "offset");
                this.transforms = [this.points, this.lines].map((shader) => ({
                  shader,
                  camera: gl.getUniformLocation(shader, "camera"),
                  scale: gl.getUniformLocation(shader, "scale"),
                  axis: gl.getUniformLocation(shader, "axis"),
                }));
              }

              resize(width, height, density, gain, colors, count, backdrop) {
                const gl = this.gl;
                gl.canvas.width = width;
                gl.canvas.height = height;
                gl.viewport(0, 0, width, height);
                gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, width, height, 0, gl.RGBA, gl.UNSIGNED_BYTE, backdrop);
                for (const shader of [this.lines, this.points]) {
                  gl.useProgram(shader);
                  const location = (name) => gl.getUniformLocation(shader, name);
                  gl.uniform2f(location("viewport"), width, height);
                  gl.uniform1f(location("density"), density);
                  gl.uniform1f(location("gain"), gain);
                  gl.uniform1i(location("strands"), count);
                  gl.uniform3fv(
                    location("ramp"),
                    colors.flat().map((c) => c / 255),
                  );
                }
              }

              // A point block and a circular trail block share one persistent allocation.
              // Mirror row zero at the far end, so both vertices of a wraparound segment
              // are adjacent. Multiple updates before a paint coalesce into at most two spans.
              upload(data) {
                const gl = this.gl;
                const {points, trails, dirtyRows, head, capacity, width} = data;
                const stride = width * 3;
                const size = points.byteLength + trails.byteLength + stride * 4;
                if (size !== this.bytes) {
                  gl.bufferData(gl.ARRAY_BUFFER, size, gl.DYNAMIC_DRAW);
                  this.bytes = size;
                }
                gl.bufferSubData(gl.ARRAY_BUFFER, 0, points);
                if (!dirtyRows) return;
                const start = (head + 1 - dirtyRows + capacity) % capacity;
                const first = Math.min(dirtyRows, capacity - start);
                gl.bufferSubData(gl.ARRAY_BUFFER, points.byteLength + start * stride * 4,
                  trails, start * stride, first * stride);
                if (first < dirtyRows) {
                  gl.bufferSubData(gl.ARRAY_BUFFER, points.byteLength, trails, 0, (dirtyRows - first) * stride);
                }
                if (!start || first < dirtyRows) {
                  gl.bufferSubData(gl.ARRAY_BUFFER, points.byteLength + trails.byteLength, trails, 0, stride);
                }
              }

              drawRows(data, start, rows, offset) {
                const gl = this.gl;
                const stride = data.width * 3 * 4;
                gl.uniform1f(this.offset, offset);
                for (let i = 0; i <= 1; i++) {
                  const position = data.points.byteLength + (start + i) * stride;
                  gl.vertexAttribPointer(i, 3, gl.FLOAT, false, 0, position);
                }
                gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, data.width * rows);
              }

              render(data, scale, visible) {
                const gl = this.gl;
                if (data.geometryChanged) this.upload(data);
                gl.disable(gl.BLEND);
                gl.useProgram(this.background);
                gl.drawArrays(gl.TRIANGLES, 0, 3);
                gl.enable(gl.BLEND);
                for (const t of this.transforms) {
                  gl.useProgram(t.shader);
                  gl.uniformMatrix3fv(t.camera, false, data.camera);
                  gl.uniform1f(t.scale, scale);
                  gl.uniform3fv(t.axis, data.axis);
                }
                gl.enableVertexAttribArray(0);
                gl.vertexAttribPointer(0, 3, gl.FLOAT, false, 0, 0);
                gl.useProgram(this.points);
                gl.drawArrays(gl.POINTS, 0, data.points.length / 3);
                if (visible) {
                  gl.useProgram(this.lines);
                  gl.uniform1f(this.rows, visible);
                  gl.enableVertexAttribArray(1);
                  gl.vertexAttribDivisor(0, 1);
                  gl.vertexAttribDivisor(1, 1);
                  const start = (data.head - visible + data.capacity) % data.capacity;
                  const first = Math.min(visible, data.capacity - start);
                  this.drawRows(data, start, first, 0);
                  if (first < visible) this.drawRows(data, 0, visible - first, first);
                  gl.vertexAttribDivisor(0, 0);
                  gl.disableVertexAttribArray(1);
                }
                gl.disableVertexAttribArray(0);
                return gl.canvas.transferToImageBitmap();
              }
            }

            function project(block, begin, end, target, cursor, m, axis, scale, centerX, centerY) {
              for (let i = begin; i < end; i += 3) {
                const x = block[i], y = block[i + 1], z = block[i + 2];
                const d = m[2] * x + m[5] * y + m[8] * z;
                const k = scale / (1 - 0.115 * clamp(d, -2, 2));
                target[cursor++] = centerX + k * (m[0] * x + m[3] * y + m[6] * z);
                target[cursor++] = centerY + k * (m[1] * x + m[4] * y + m[7] * z);
                target[cursor++] = clamp(0.75 + d * 0.38, 0.16, 1);
                const t = x * axis[0] + y * axis[1] + z * axis[2];
                target[cursor++] = clamp(Math.floor(32 + 32 * t), 0, 63);
              }
            }

            class Renderer {
              constructor(canvas, history) {
                this.canvas = canvas;
                this.capacity = history;
                this.camera = new Float32Array(9);
                this.axis = new Float32Array([1, 0, 0]);
                this.background = 0;
                this.ramp = shades(["#00eaff", "#9066ff", "#ff9b56"]);
              }
              palette(hex) {
                this.ramp = shades(hex.match(/.{6}/g).map((s) => "#" + s));
                this.fresh = true;
              }
              reset() {
                this.points = this.trails = this.vertices = null;
                this.filled = this.next = this.dirtyRows = 0;
                this.partial = false;
              }

              commit(packets) {
                const lanes = packets.length;
                const { width, size, rows, partial } = packets[0];
                const count = lanes * size, stride = width * 3, span = lanes * stride;
                const history = this.capacity;
                if (!this.points || this.points.length !== 3 * count ||
                    this.width !== width * lanes || this.lanes !== lanes) {
                  this.reset();
                  this.lanes = lanes;
                  this.points = new Float32Array(count * 3);
                  this.trails = new Float32Array(history * span);
                  this.width = width * lanes;
                }
                // The next writable row can hold a transient preview. A following update
                // overwrites it, while committed rows advance the ring exactly once each.
                for (let lane = 0; lane < lanes; lane++) {
                  const { coords } = packets[lane];
                  const heads = coords.subarray(stride * rows);
                  this.points.set(heads.subarray(0, stride), lane * stride);
                  this.points.set(heads.subarray(stride), span + lane * (size * 3 - stride));
                  if (!width) continue;
                  for (let i = Math.max(0, rows + 1 - history); i <= rows; i++) {
                    const row = (this.next + i) % history;
                    this.trails.set(coords.subarray(i * stride, (i + 1) * stride), row * span + lane * stride);
                  }
                }
                if (width) {
                  const advance = rows + (partial ? 0 : 1);
                  this.head = (this.next + rows) % history;
                  this.next = (this.next + advance) % history;
                  this.filled = Math.min(history, this.filled + advance);
                  const pending = this.partial && this.dirtyRows ? this.dirtyRows - 1 : this.dirtyRows;
                  this.dirtyRows = Math.min(history, pending + rows + 1);
                  this.partial = partial;
                }
                this.segments = Math.max(0, Math.min(history - 1, this.filled - (partial ? 0 : 1)));
                this.geometryChanged = this.fresh = true;
              }
              show(yaw, pitch, roll, zoom, segments) {
                const canvas = this.canvas;
                if (!canvas || !this.points || !canvas.clientWidth || !canvas.clientHeight) return false;
                const tail = Math.min(this.segments, segments);
                const lost = this.accelerated?.gl.isContextLost();
                if (
                  !lost &&
                  !this.fresh &&
                  yaw === this.yaw &&
                  pitch === this.pitch &&
                  roll === this.roll &&
                  zoom === this.zoom &&
                  tail === this.tail &&
                  this.w === canvas.clientWidth &&
                  this.h === canvas.clientHeight &&
                  this.density === devicePixelRatio
                )
                  return false;
                this.fresh = false;
                this.yaw = yaw;
                this.pitch = pitch;
                this.roll = roll;
                this.zoom = zoom;
                this.tail = tail;
                this.w = canvas.clientWidth;
                this.h = canvas.clientHeight;
                this.density = devicePixelRatio;
                rotation(this.camera, yaw, pitch, roll);
                this.draw(this.points, this.trails, this.width, zoom, tail);
                this.geometryChanged = false;
                this.dirtyRows = 0;
                return true;
              }
              draw(points, trails, count, zoom, visible) {
                const canvas = this.canvas;
                const w = this.w,
                  h = this.h;
                if (!canvas || !w || !h) return;
                const dpr = Math.min(this.density, 1.65, 1800 / w, 1300 / h);
                if (this.accelerated === undefined) {
                  this.accelerated = Accelerated.create();
                  if (this.accelerated) {
                    this.output = canvas.getContext("bitmaprenderer");
                    if (!this.output) this.accelerated = null;
                  }
                }
                // A lost context still leaves the CPU renderer and every trajectory intact.
                if (this.accelerated?.gl.isContextLost()) {
                  this.accelerated = null;
                  this.backdrop = undefined;
                }
                const gain = Math.min(1, w / 780) * dpr;
                if (!this.accelerated && !this.ctx) {
                  const target = this.output ? new OffscreenCanvas(1, 1) : canvas;
                  this.ctx = target.getContext("2d", { alpha: false, willReadFrequently: true });
                }
                const ctx = this.ctx;
                const colors = this.ramp;
                if (
                  this.backdrop === undefined ||
                  canvas.width !== Math.round(w * dpr) ||
                  canvas.height !== Math.round(h * dpr) ||
                  this.colors !== colors ||
                  this.drawnWidth !== count
                ) {
                  canvas.width = Math.round(w * dpr);
                  canvas.height = Math.round(h * dpr);
                  this.colors = colors;
                  this.drawnWidth = count;
                  this.backdrop = this.layer(w, h, dpr);
                  if (this.accelerated) {
                    this.accelerated.resize(canvas.width, canvas.height, dpr, gain, colors, count, this.backdrop);
                  } else {
                    if (this.output) {
                      ctx.canvas.width = canvas.width;
                      ctx.canvas.height = canvas.height;
                    }
                    this.flares = [4, 7].map((r) => flare(canvas.width, Math.round(r * dpr)));
                    this.image = ctx.createImageData(canvas.width, canvas.height);
                    // Lower-resolution light field. Bilinear upsampling produces the soft
                    // glow without a full-screen blur of the sharp geometry.
                    this.light = document.createElement("canvas");
                    this.light.width = Math.ceil(canvas.width / 10);
                    this.light.height = Math.ceil(canvas.height / 10);
                    this.halo = ctx.createImageData(this.light.width, this.light.height);
                    this.lightContext = this.light.getContext("2d", { alpha: false });
                  }
                }
                const scale = Math.min(w * 0.392, h * 0.46) * zoom * dpr;
                if (this.accelerated) {
                  this.output.transferFromImageBitmap(this.accelerated.render(this, scale, visible));
                  return;
                }
                const n = points.length / 3;
                const length = n + (visible + 1) * count;
                if (!this.vertices || this.vertices.length < length * 4) {
                  const limit = (n + this.capacity * count) * 4;
                  const grow = (this.vertices?.length ?? 0) * 2;
                  this.vertices = new Float32Array(Math.min(limit, Math.max(grow, length * 4)));
                }
                const p = this.vertices;
                const x0 = canvas.width / 2, y0 = canvas.height / 2;
                project(points, 0, points.length, p, 0, this.camera, this.axis, scale, x0, y0);
                if (visible) {
                  // Project only the visible rows. Reuse the projected heads as the last row.
                  const start = (this.head - visible + this.capacity) % this.capacity;
                  const first = Math.min(visible, this.capacity - start);
                  const row = count * 3;
                  project(trails, start * row, (start + first) * row, p, n * 4,
                    this.camera, this.axis, scale, x0, y0);
                  if (first < visible) {
                    project(trails, 0, (visible - first) * row, p, (n + first * count) * 4,
                      this.camera, this.axis, scale, x0, y0);
                  }
                  p.copyWithin((length - count) * 4, 0, count * 4);
                }
                // One additive buffer avoids thousands of individual canvas strokes per frame.
                const pixels = this.image.data;
                const W = canvas.width,
                  H = canvas.height;
                pixels.set(this.backdrop);
                const halo = this.halo.data,
                  gw = this.light.width,
                  gh = this.light.height;
                halo.fill(0);
                for (let a = 3; a < halo.length; a += 4) halo[a] = 255;
                const stride = 4 * count;

                const end = (length - count) * 4;
                const start = end - stride * visible;
                for (let row = start; row < end; row += stride) {
                  const age = (row - start + stride) / (end - start);
                  const intensity = (0.12 + 0.31 * age + 0.5 * age ** 5) * gain;
                  for (let i = row; i < row + stride; i += 4) {
                    const x = p[i],
                      y = p[i + 1],
                      dx = p[i + stride] - x,
                      dy = p[i + stride + 1] - y;
                    const wide = Math.abs(dx) >= Math.abs(dy);
                    const major = wide ? dx : dy;
                    const run = Math.abs(major);
                    if (run < 0.001 || !Number.isFinite(run)) continue;
                    const slope = (wide ? dy : dx) / major;
                    const strength = intensity * p[i + 2] * Math.sqrt(1 + slope * slope);
                    const tint = colors[p[i + 3]];
                    stamp(halo, gw, gh, x / 10, y / 10, tint, strength * run * 0.009);
                    // Walk along the dominant axis. Split coverage between just two
                    // neighbors. Shared vertices belong to exactly one half-open segment.
                    const a = wide ? x : y,
                      b = wide ? y : x;
                    const delta = wide ? W * 4 : 4;
                    const begin = Math.max(0, Math.ceil(Math.min(a, a + major)));
                    const last = Math.min(wide ? W : H, Math.ceil(Math.max(a, a + major)));
                    const high = wide ? H - 1 : W - 1;
                    let at = b + (begin - a) * slope;
                    for (let j = begin; j < last; j++, at += slope) {
                      if (at < 0 || at >= high) continue;
                      const k = at | 0;
                      const offset = wide ? (k * W + j) * 4 : (j * W + k) * 4;
                      const fraction = strength * (at - k);
                      add(pixels, offset, tint, strength - fraction);
                      add(pixels, offset + delta, tint, fraction);
                    }
                  }
                }
                for (let i = 0; i < n * 4; i += 4) {
                  const power = (i < stride ? 3.2 : 1.3) * p[i + 2] * gain;
                  stamp(halo, gw, gh, p[i] / 10, p[i + 1] / 10, colors[p[i + 3]], power * 0.018);
                  stamp(pixels, W, H, p[i], p[i + 1], colors[p[i + 3]], power);
                }
                for (let i = 0; i < stride; i += 4) {
                  const x = Math.round(p[i]),
                    y = Math.round(p[i + 1]),
                    depth = p[i + 2];
                  if (x < 20 || x >= W - 20 || y < 20 || y >= H - 20) continue;
                  const { offsets, strengths } = this.flares[depth > 0.65 ? 1 : 0];
                  const center = (y * W + x) * 4;
                  const tint = colors[p[i + 3]];
                  for (let j = 0; j < offsets.length; j++)
                    add(pixels, center + offsets[j], tint, strengths[j] * depth);
                }
                this.lightContext.putImageData(this.halo, 0, 0);
                ctx.putImageData(this.image, 0, 0);
                ctx.globalCompositeOperation = "lighter";
                ctx.globalAlpha = 0.88;
                ctx.drawImage(this.light, 0, 0, gw * 10, gh * 10);
                if (this.output) this.output.transferFromImageBitmap(ctx.canvas.transferToImageBitmap());
              }

              layer(w, h, ratio) {
                const layer = document.createElement("canvas");
                layer.width = Math.round(w * ratio);
                layer.height = Math.round(h * ratio);
                const ctx = layer.getContext("2d");
                ctx.scale(ratio, ratio);
                ctx.fillStyle = "#" + this.background.toString(16).padStart(6, "0");
                ctx.fillRect(0, 0, w, h);
                this.paint?.({ctx, width: w, height: h});
                return ctx.getImageData(0, 0, layer.width, layer.height).data;
              }

              save(name) {
                this.canvas.toBlob((blob) => {
                  if (!blob) return;
                  const link = document.createElement("a");
                  link.href = URL.createObjectURL(blob);
                  link.download = name;
                  link.click();
                  setTimeout(() => URL.revokeObjectURL(link.href), 30000);
                });
              }
            }

            if (!(node instanceof HTMLCanvasElement)) throw new Error("Particle plots require a canvas");
            return new Renderer(node, capacity);
          """)
  public static native JSObject create(JSObject node, int capacity);
}
