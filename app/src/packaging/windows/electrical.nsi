; NSIS script of the Windows setup. Built by :app:windowsInstaller (makensis in a Docker container), which passes:
;   VERSION (1.2.3), VI_VERSION (four numeric parts, 1.2.3.0), OUT_FILE, RUNTIME_DIR (the jlink image; its last path segment must be "runtime"),
;   ICON_FILE (.ico), LICENSE_FILE, LAUNCH_ARGS (JVM options and the module launch arguments of javaw.exe)
Unicode true
SetCompressor /SOLID lzma
RequestExecutionLevel user          ; per-user install, no administrator rights

!include "MUI2.nsh"
!include "FileFunc.nsh"
!include "LogicLib.nsh"
!include "x64.nsh"

!insertmacro GetSize

!define APP_NAME "Electrical"
!define UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}"

Name "${APP_NAME}"
OutFile "${OUT_FILE}"
InstallDir "$LOCALAPPDATA\Programs\${APP_NAME}"
InstallDirRegKey HKCU "${UNINSTALL_KEY}" "InstallLocation"   ; an update goes to the folder of the installed version
BrandingText "${APP_NAME} ${VERSION}"

VIProductVersion "${VI_VERSION}"
VIAddVersionKey "ProductName" "${APP_NAME}"
VIAddVersionKey "FileDescription" "${APP_NAME} setup"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "CompanyName" "Electrical"
VIAddVersionKey "LegalCopyright" "Electrical"

!define MUI_ICON "${ICON_FILE}"
!define MUI_UNICON "${ICON_FILE}"
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_FUNCTION LaunchApp

; the licence page shows the third-party notices of everything bundled
!insertmacro MUI_PAGE_LICENSE "${LICENSE_FILE}"
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

; the first language is the fallback (uk is the reference language of the project)
!insertmacro MUI_LANGUAGE "Ukrainian"
!insertmacro MUI_LANGUAGE "English"

LangString SEC_APP ${LANG_UKRAINIAN} "Electrical (обов'язково)"
LangString SEC_APP ${LANG_ENGLISH} "Electrical (required)"
LangString SEC_DESKTOP ${LANG_UKRAINIAN} "Ярлик на робочому столі"
LangString SEC_DESKTOP ${LANG_ENGLISH} "Desktop shortcut"
LangString DESC_APP ${LANG_UKRAINIAN} "Програма та вбудоване середовище виконання Java."
LangString DESC_APP ${LANG_ENGLISH} "The application and its bundled Java runtime."
LangString DESC_DESKTOP ${LANG_UKRAINIAN} "Додати ярлик Electrical на робочий стіл."
LangString DESC_DESKTOP ${LANG_ENGLISH} "Add an Electrical shortcut to the desktop."
LangString MSG_RUNNING ${LANG_UKRAINIAN} "Electrical зараз запущено. Закрийте програму та натисніть «Повторити»."
LangString MSG_RUNNING ${LANG_ENGLISH} "Electrical is running. Close the application and click Retry."
LangString MSG_NEED64 ${LANG_UKRAINIAN} "Electrical потребує 64-бітної версії Windows."
LangString MSG_NEED64 ${LANG_ENGLISH} "Electrical requires 64-bit Windows."

; refuses 32-bit Windows (the bundled runtime is x64)
Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_OK|MB_ICONSTOP "$(MSG_NEED64)"
    Abort
  ${EndIf}
  Call CheckNotRunning
FunctionEnd

; the running application keeps jvm.dll loaded, so it cannot be opened for writing: ask to close it, or cancel
!macro CHECK_NOT_RUNNING PREFIX
Function ${PREFIX}CheckNotRunning
  ; the updater starts this setup and closes the application right after: wait silently (up to ~15 s) before asking
  StrCpy $1 0
  ${Do}
    ClearErrors
    ${IfNot} ${FileExists} "$INSTDIR\runtime\bin\server\jvm.dll"
      ${Break}
    ${EndIf}
    FileOpen $0 "$INSTDIR\runtime\bin\server\jvm.dll" a
    ${IfNot} ${Errors}
      FileClose $0
      ${Break}
    ${EndIf}
    ${If} $1 < 30
      IntOp $1 $1 + 1
      Sleep 500
      ${Continue}
    ${EndIf}
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "$(MSG_RUNNING)" IDRETRY +2
    Abort
  ${Loop}
FunctionEnd
!macroend
!insertmacro CHECK_NOT_RUNNING ""
!insertmacro CHECK_NOT_RUNNING "un."

Function un.onInit
  Call un.CheckNotRunning
FunctionEnd

Section "$(SEC_APP)" SecApp
  SectionIn RO
  SetOutPath "$INSTDIR"
  ; an update replaces the runtime as a whole, so no file of an older runtime stays behind (the offline
  ; documentation is runtime\docs: it is installed, updated and uninstalled with the runtime)
  RMDir /r "$INSTDIR\runtime"
  File /r "${RUNTIME_DIR}"
  File "/oname=${APP_NAME}.ico" "${ICON_FILE}"
  WriteUninstaller "$INSTDIR\uninstall.exe"

  CreateShortCut "$SMPROGRAMS\${APP_NAME}.lnk" "$INSTDIR\runtime\bin\javaw.exe" "${LAUNCH_ARGS}" "$INSTDIR\${APP_NAME}.ico" 0

  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayName" "${APP_NAME}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "Publisher" "Electrical"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayIcon" "$INSTDIR\${APP_NAME}.ico"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "UninstallString" '"$INSTDIR\uninstall.exe"'
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "EstimatedSize" $0
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoRepair" 1
SectionEnd

Section /o "$(SEC_DESKTOP)" SecDesktop
  SetOutPath "$INSTDIR"
  CreateShortCut "$DESKTOP\${APP_NAME}.lnk" "$INSTDIR\runtime\bin\javaw.exe" "${LAUNCH_ARGS}" "$INSTDIR\${APP_NAME}.ico" 0
SectionEnd

!insertmacro MUI_FUNCTION_DESCRIPTION_BEGIN
  !insertmacro MUI_DESCRIPTION_TEXT ${SecApp} "$(DESC_APP)"
  !insertmacro MUI_DESCRIPTION_TEXT ${SecDesktop} "$(DESC_DESKTOP)"
!insertmacro MUI_FUNCTION_DESCRIPTION_END

Function LaunchApp
  SetOutPath "$INSTDIR"
  Exec '"$INSTDIR\runtime\bin\javaw.exe" ${LAUNCH_ARGS}'
FunctionEnd

; the user's panels (%APPDATA%\Electrical) are never touched
Section "Uninstall"
  Delete "$SMPROGRAMS\${APP_NAME}.lnk"
  Delete "$DESKTOP\${APP_NAME}.lnk"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\${APP_NAME}.ico"
  Delete "$INSTDIR\uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${UNINSTALL_KEY}"
SectionEnd
