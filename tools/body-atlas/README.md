# Body atlas

Source of the body figure's path data (`app/src/main/java/com/ironlog/app/ui/body/BodyAtlas.kt`).

Shapes are built from shared boundaries (`front.js`, `back.js`), so two neighbouring muscles always
meet on exactly the same curve; `geo.js` cuts and joins those boundaries.

```bash
node render.js front back        # checks, out/atlas.json, out/preview.html
node shot.js                     # out/preview.png (Playwright)
node gen-kotlin.js ../../app/src/main/java/com/ironlog/app/ui/body/BodyAtlas.kt
```

Then run `./gradlew :app:testDebugUnitTest --tests '*BodyAtlas*' -Pscreenshots` for the tests and
the pictures 50 to 52.
