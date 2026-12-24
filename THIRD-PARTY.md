# Third-party code and assets

- **Inter** (`app/src/main/res/font/inter_variable.ttf`, Inter 4.001): SIL Open Font License 1.1, copyright the Inter
  Project Authors (github.com/rsms/inter); the notice and the licence are in the file itself. Android's typeface
  (DECISIONS 421), and Seerr's own. The OFL lets it be bundled and shipped in an app, not sold on its own. The tvOS app
  ships none: its words are SF Pro, the system's (DECISIONS 186). The logo's word has letters of its own (399).
- **SeerrTV** (github.com/devmesh-git/seerrtv, MIT, copyright 2024 DevMesh and the Seerr
  Community): where a file here is lifted or adapted from it, the file's header says so, and the
  MIT notice below applies to that code. A read-only checkout for reference lives outside the
  repo. Lifted so far: the client's edge cases (`core/SeerrClient.kt`), the models
  (`core/model/`), and the Plex deep link's form (`util/PlexDeepLink.kt`, in
  `core/rules/Plex.kt`).
- **Seerr** (github.com/seerr-team/seerr, MIT, copyright 2020 sct): the API this app talks to (`seerr-api.yml`). No
  code is copied. Its colours are used: Seerr's indigo on prominent buttons, its slate greys (DECISIONS 396, 403) and
  its status colours, its icon's gradient in Hither's logo; Android's request card puts a title's words, status and
  poster over its backdrop, as Seerr's does.
  Its rating marks (`src/assets/rt_fresh.svg`, `rt_rotten.svg`, `rt_aud_fresh.svg`, `rt_aud_rotten.svg`,
  `services/imdb.svg`) are in the tvOS app as SVGs (`tvos/Hither/Assets.xcassets/Ratings/`; M6, DECISIONS 98, M7
  part 3), and converted unchanged into `app/src/main/res/drawable/rating_*.xml` in the Android app (424), under the MIT
  notice below; the marks themselves are Rotten Tomatoes' and IMDb's, used as Seerr uses them, beside their scores.
- **Hither's logo** (`docs/brand/hither_*.svg`, H1, DECISIONS 290) is its own: a soft square tile with a dark
  comet cut in it, and the word "hither". No shape or letter of Seerr's logo is used (the app's logo before H1, adapted
  from Seerr's `os_icon.svg` and `logo_full.svg`, is gone). What it keeps of Seerr's is the style: the tile's
  gradient is the two colours of Seerr's icon (`#C395FC` to `#4F65F5`, along the same line), with a white gloss and a
  dark cut with a soft shadow as Seerr's icon draws them; credited here, under the MIT notice below, in the copy of this file inside each app.
  The word is drawn for this logo (DECISIONS 399): no font's outline and no letter of Seerr's is in it.
- **Compose for TV** (`androidx.tv:tv-material`, Apache 2.0, Google; A1, DECISIONS 291) and the **Material icons** it
  brings (`androidx.compose.material:material-icons-core`, Apache 2.0, Google): the Android app's theme, buttons and,
  from A2, its tabs, cards and lists; the states' symbols (`StateView`). Like the other AndroidX libraries (Activity, Compose, Core,
  DataStore, Lifecycle, ProfileInstaller, TvProvider, WorkManager), under the licence at the end of this file.
- **OkHttp** (`com.squareup.okhttp3:okhttp`, Apache 2.0, Square) and its **Okio** (`com.squareup.okio:okio`, Apache 2.0,
  Square): the Android app's connections, under Ktor's OkHttp engine and Coil. OkHttp carries the **Public Suffix List**
  (publicsuffix.org, Mozilla Public License 2.0, https://mozilla.org/MPL/2.0/), unmodified; its source is at
  https://publicsuffix.org/list/public_suffix_list.dat.
- **Coil** (`io.coil-kt.coil3`, Apache 2.0, Coil Contributors): loads the Android app's pictures.
- **Lucide** (lucide.dev, ISC, Lucide Icons and Contributors) and **Feather** (feathericons.com, MIT, Cole Bemis), from which
  Lucide grew: the shapes of the Android app's line icons that name them (`ui/components/Icons.kt`), under the notices
  below.
- **Ktor's Darwin engine** (`io.ktor:ktor-client-darwin`, Apache 2.0, JetBrains; M7): the HTTP engine of
  `core`'s tvOS targets, linked into `HitherCore.xcframework`, as Ktor's core already is. Like the other Kotlin
  libraries (Ktor, kotlinx), and **Kotlin**'s own library (Apache 2.0, JetBrains), it ships in both apps
  under the licence at the end of this file.
- **ZXing** (`com.google.zxing:core`, Apache 2.0, the ZXing authors; DECISIONS 407): makes the QR code on Android's Report a
  Problem page, and reads it back in the tests. The Apple TV app's code is Core
  Image's own, tvOS's.
- **SKIE** (`co.touchlab.skie`, Apache 2.0, Touchlab; M7, DECISIONS 160): a Kotlin compiler plugin that
  shapes `HitherCore.xcframework`'s Swift API, and compiles its own small Swift runtime (the async and flow
  bridges) into the framework, so the tvOS app links that runtime too. A build tool otherwise: its analytics are
  switched off.
- **XcodeGen** (github.com/yonaskolb/XcodeGen, MIT, Yonas Kolb; M7, DECISIONS 165): writes `tvos/Hither.xcodeproj` from
  `tvos/project.yml`. A build tool, installed from Homebrew, not vendored; nothing of it is in the app.
- **TMDB logo** (`app/src/main/res/drawable/tmdb_logo.xml`): TMDB's "blue_short" logo from
  themoviedb.org/about/logos-attribution, used as TMDB's attribution rules require and allow
  (`docs/attribution.md`): on the About page, unmodified, less prominent than Hither's own mark,
  and since M6 beside TMDB's score on the media page, as Seerr's web shows it. The tvOS app's title page carries it
  as an SVG (`tvos/Hither/Assets.xcassets/Ratings/tmdb_logo.imageset`), the same logo unmodified, and since part 6a
  its About page beside TMDB's notice, as Android's does. It is TMDB's, not
  covered by this repository's licence.

## MIT notice for Seerr's rating marks, colours and icon gradient

MIT License. Copyright (c) 2020 sct.
Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
associated documentation files (the "Software"), to deal in the Software without restriction,
including without limitation the rights to use, copy, modify, merge, publish, distribute,
sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions: The above copyright notice and this
permission notice shall be included in all copies or substantial portions of the Software. THE
SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## MIT notice for lifted SeerrTV code

MIT License

Copyright (c) 2024 DevMesh (original author)
Copyright (c) 2024 Seerr Community

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## ISC notice for Lucide's icons

ISC License

Copyright (c) 2026 Lucide Icons and Contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN
ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF
OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.

## MIT notice for Feather's icons

Copyright (c) 2013-present Cole Bemis

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## Apache License 2.0

For every library above marked Apache 2.0.

```text
Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS

   APPENDIX: How to apply the Apache License to your work.

      To apply the Apache License to your work, attach the following
      boilerplate notice, with the fields enclosed by brackets "[]"
      replaced with your own identifying information. (Don't include
      the brackets!)  The text should be enclosed in the appropriate
      comment syntax for the file format. We also recommend that a
      file or class name and description of purpose be included on the
      same "printed page" as the copyright notice for easier
      identification within third-party archives.

   Copyright [yyyy] [name of copyright owner]

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
```
