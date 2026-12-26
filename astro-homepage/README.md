# Astro homepage rebuild

Tessera reimplementation of the [astro.build](https://astro.build/) marketing homepage. Inner Astro pages and [docs.astro.build](https://docs.astro.build/) are out of scope; links leave this site.

The live homepage reports Astro v7.5.2. This rebuild copies the visible homepage sections: header, hero, announcement, CTAs, install chip, logo wall, feature sections, themes, agencies, sponsors, and footer.

## Build and preview

From the Tessera repository root, with JDK 25:

```sh
./mvnw -pl tessera-compiler -am install -DskipTests
./mvnw -f astro-homepage/pom.xml compile exec:java \
  -Dexec.args="--output astro-homepage/target/site --resources astro-homepage/src/main/resources"
jwebserver -b 127.0.0.1 -d astro-homepage/target/site -p 8090
```

Open `http://127.0.0.1:8090/`.
