#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
sdk=$(dotnet --list-sdks | tail -1 | awk '{gsub(/[][]/,"",$2); print $2"/"$1}')
out=out/PinCollector
mkdir -p out
fetch(){
  if [ ! -d "out/$1" ]; then
    curl -fLsS "https://api.nuget.org/v3-flatcontainer/$1/$2/$1.$2.nupkg" -o "out/$1.zip"
    unzip -qo "out/$1.zip" -d "out/$1"
  fi
}
fetch microsoft.web.webview2 1.0.2903.40
fetch microsoft.netframework.referenceassemblies.net48 1.0.3
web=out/microsoft.web.webview2
ref=out/microsoft.netframework.referenceassemblies.net48/build/.NETFramework/v4.8
mkdir -p "$out/ui"
cp "$web"/lib/net462/Microsoft.Web.WebView2.{WinForms,Core}.dll "$web"/runtimes/win-x64/native/WebView2Loader.dll "$out"
cp "$web/LICENSE.txt" "$out/WebView2-LICENSE.txt"
cp "$web/NOTICE.txt" "$out/WebView2-NOTICE.txt"
cp ../LICENSE ../app/src/main/assets/read.js "$out"
cp ui/* "$out/ui/"
cp PinCollector.exe.config README.md "$out"
dotnet "$sdk/Roslyn/bincore/csc.dll" -nologo -noconfig -nostdlib+ -target:winexe -platform:x64 -deterministic -optimize+ -out:"$out/PinCollector.exe" \
  -r:"$ref"/{mscorlib,System,System.Core,System.Windows.Forms,System.Drawing,System.Net.Http,System.Web.Extensions}.dll \
  -r:"$out"/Microsoft.Web.WebView2.{Core,WinForms}.dll Program.cs Storage.cs
cd out
python3 -m zipfile -c PinCollector-Windows-x64.zip PinCollector
sha256sum PinCollector-Windows-x64.zip > SHA256SUMS
