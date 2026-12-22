#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
sdk=$(dotnet --list-sdks | grep '^8\.' | tail -1 | awk '{gsub(/[][]/,"",$2); print $2"/"$1}')
mkdir -p out/test
cp "$sdk/DotnetTools/dotnet-format/System.Drawing.Common.dll" out/test
refs=()
for f in "$sdk"/../../packs/Microsoft.NETCore.App.Ref/8.*/ref/net8.0/*.dll; do refs+=("-r:$f"); done
dotnet "$sdk/Roslyn/bincore/csc.dll" -nologo -nostdlib+ -out:out/test/StorageTest.dll "${refs[@]}" -r:out/test/System.Drawing.Common.dll Storage.cs StorageTest.cs
echo '{"runtimeOptions":{"tfm":"net8.0","framework":{"name":"Microsoft.NETCore.App","version":"8.0.0"}}}' > out/test/StorageTest.runtimeconfig.json
dotnet out/test/StorageTest.dll
