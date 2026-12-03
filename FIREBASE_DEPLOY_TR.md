# Chess Arena — Firebase dağıtımı

Uygulama kodu ve güvenli sunucu işlevleri depoya eklenmiştir. Gerçek çevrimiçi eşleştirme, hamle doğrulama, arkadaş istekleri, davetler, Elo ve ödüllerin çalışması için bu backend'in Firebase projesine bir kez dağıtılması gerekir.

## Gerekli tek seferlik kurulum

1. Firebase Console'da `satranc-6f4ae` projesinin planını **Blaze** olarak etkinleştirin. Cloud Functions dağıtımı ve çalıştırılması için faturalandırma hesabı gerekir. İsterseniz Google Cloud Billing'de bütçe uyarısı oluşturun.
2. Google Cloud Console → IAM ve Yönetici → Hizmet hesapları bölümünde bu proje için dağıtım hizmet hesabı oluşturun. Firebase/Cloud Functions dağıtımı için gerekli izinleri verin ve JSON anahtarı üretin.
3. GitHub deposunda Settings → Secrets and variables → Actions → New repository secret yolunu açın.
4. Secret adını tam olarak `FIREBASE_SERVICE_ACCOUNT` yapın; JSON anahtar dosyasının tüm içeriğini değer olarak ekleyin.
5. GitHub deposunda Actions → **Deploy Chess Arena Firebase backend** → Run workflow seçin.

Dağıtım iş akışı Cloud Functions, Firestore güvenlik kuralları ve sorgu indekslerini otomatik yayımlar. JSON anahtarını asla kaynak dosyalara veya sohbete koymayın.

## Dağıtılan işlevler

- Hesap açıldığında oyuncu profili oluşturma
- Dereceli/derecesiz rakip eşleştirme
- Sunucuda satranç hamlesi doğrulama
- Elo, günlük/haftalık/genel puanlar ve altın ödülleri
- Arkadaşlık isteği ve arkadaş daveti
- Arkadaş maç davetini kabul etme

Android APK'sı ayrı GitHub Actions iş akışıyla oluşturulur.
