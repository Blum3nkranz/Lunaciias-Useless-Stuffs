# Bundled conversion library

`legacy-item-dfu-1.0.4+26.1.2.jar` is the exact Apache-2.0 library shipped in
Skyblocker `6.10.4+26.1.2`, source reference commit
`64fd061b9eee19cdd2392d3baf96ef780acc6435`.

- Upstream project: https://github.com/AzureAaron/legacy-item-dfu
- SHA-256: `4afed965c72e790f93646951dff905a5ff43e16bc3e0194a7e182759da693c56`
- Original entry: `META-INF/jars/legacy-item-dfu-1.0.4+26.1.2.jar`
- Licence: `licenses/Legacy-Item-DFU-Apache-2.0.txt`
- This library converts the NEU repository's legacy item NBT to modern components.
- It is vendored because the upstream Maven repository no longer lists the 26.1.2
  version. The published 26.2 artifact is not substituted for the tested 26.1.2 binary.
- The currently published 1.0.4 source is commit
  `1f0eaed1a4520983b49facdb3071e80730ef4d43` (26.2). It is a related source reference,
  not claimed to be a byte-for-byte reproducible source of this 26.1.2 artifact.

No Skyblocker, REI or NEU mod JAR is redistributed. The optional REI API is only a
compile-time dependency. LUS reads the MIT NEU data itself and does not bundle
neurepoparser or JGit.
