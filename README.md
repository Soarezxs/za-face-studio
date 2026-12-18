# ZA PES Face Studio (Android nativo, Kotlin + OpenGL ES 2.0)
Compilar o APK na nuvem (GitHub Actions): envie esta pasta para um repositório; em Actions > Build APK > Artifacts baixe ZAFaceStudio-apk (app-debug.apk) e instale.
Local: Android Studio, abrir a pasta e rodar assembleDebug.
Implementado (NÃO compilado nem testado em aparelho): importar foto (Photo Picker), mostrar foto, criar cabeça (cor de pele/cabelo da foto + projeção frontal), 3D com rotação/zoom, componentes separados (rosto, cabelo, barba, bigode, olhos, sobrancelhas, pescoço, orelhas), proporções, salvar/abrir projeto (JSON), exportar cada componente em OBJ para Download/ZAFaceStudio.
Não implementado: pontos faciais (MediaPipe), reconstrução real a partir da foto, editor de textura/UV, exportação GLB e PNG, conversão para o PES 2018.
