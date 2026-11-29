# Chess Arena - Android başlangıç projesi

Bu depo, Android WebView kabuğu ve yerel HTML arayüzü içeren başlangıç projesidir.

## Telefonda APK oluşturma

1. Proje dosyalarını GitHub deposunun kök dizinine yükleyin. `.github/workflows/android-apk.yml` dosyası da yüklenmiş olmalıdır.
2. GitHub deposunda **Actions** sekmesini açın.
3. **Chess Arena Android APK** iş akışını seçin ve **Run workflow** düğmesine dokunun. `main` veya `master` dalına gönderilen her yeni commit de derlemeyi başlatır.
4. İşlem tamamlanınca ilgili çalıştırmanın **Artifacts** bölümünden `chess-arena-debug-apk` dosyasını indirin.
5. ZIP içindeki `app-debug.apk` dosyasını Android telefona kurun. Gerekirse Android ayarlarından bu kaynağa uygulama yükleme izni verin.

## Proje kapsamı

Bu paket bir başlangıç uygulamasıdır; tam çevrimiçi satranç oyunu, sunucu, hesap sistemi, eşleştirme veya derecelendirme altyapısı henüz tamamlanmış değildir. APK derlemesinin başarılı olduğu, GitHub Actions üzerinde ilk derleme tamamlanmadan varsayılmamalıdır.
