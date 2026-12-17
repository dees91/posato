# Polityka prywatności Posato

Obowiązuje od 17 grudnia 2026 r.

Posato nie wysyła zestawów, listy stron, wyboru aplikacji, sesji,
harmonogramów ani danych przestrzeni do swojego twórcy. Nie ma konta
Posato, analityki, reklam ani serwera prowadzonego przez Posato. Ta polityka
obejmuje Posato na Maca, iPhone'a, Linuxa, Androida i Windows. Opcjonalna synchronizacja
z iCloud albo przez folder, wstrzymywanie na każdym urządzeniu oraz żądania
aktualizacji na macOS są opisane poniżej.

## Dane, które Posato przechowuje na urządzeniach

Aby działać, Posato zapisuje na każdym urządzeniu:

- zestawy: ich nazwy, który zestaw jest domyślny, które domeny stron każdy
  zawiera, dla każdej strony, czy otwiera się na chwilę w trakcie pauzy, jak
  często i na jak długo, albo jej dzienny limit, oraz które aplikacje wybrano
  dla każdego na tym
  urządzeniu, zapisane jako wybory dostarczone przez system, których Posato
  nie może odczytać jako nazw aplikacji na iPhonie; na Macu, Linuxie,
  Androidzie i Windows Posato zapisuje, które to aplikacje;
- sesje: kiedy się zaczynają i kończą, którego zestawu każda użyła i czy
  zakończyły się wcześniej;
- dla strony z dziennym limitem każde okno, o które poprosisz w trakcie
  pauzy: która to strona, kiedy się zaczęło, na jak długo, na który dzień
  zostało policzone, jaki limit obowiązywał i czy zamknięto je wcześniej;
  przy wyłączonej synchronizacji okna zostają na urządzeniu przez dwa dni, a
  przy włączonej co najmniej 8 dni, jako część opisanej niżej historii
  zsynchronizowanych zmian;
- harmonogramy: ich nazwy, ich zestawy, dni tygodnia i godziny powtarzania,
  czy każdy jest włączony, które zaplanowane pauzy pominięto albo
  zakończono wcześniej oraz kiedy w którejś z nich zrobiono przerwę, na jak długo i
  czy zakończono ją wcześniej;
- historię zaplanowanych pauz: dla każdego dnia z ostatniego roku, w którym
  była zaplanowana pauza, czy pauzy przebiegły zgodnie z planem, czy którąś
  zakończono wcześniej. Każde urządzenie wylicza ją z harmonogramów i prowadzi
  własną; nigdy nie jest synchronizowana ani eksportowana, a **Wyczyść
  historię** w Harmonogramach ją usuwa;
- ustawienia, takie jak to, czy synchronizacja jest włączona, który folder
  wybrano do synchronizacji przez folder oraz czy pomocnik macOS jest
  włączony;
- gdy synchronizacja jest włączona, kiedy to urządzenie ostatnio zakończyło
  synchronizację.

Każde urządzenie zapisuje też, kiedy każdy harmonogram ostatnio się na nim
zmienił, żeby historia liczyła tylko pauzy, które zaczęły się po tej zmianie;
nigdzie tego nie wysyła i usuwa to razem z harmonogramem.

Posato nie zapisuje, kiedy strona otworzyła się na chwilę, czy ją
odwiedzono ani na jak długo. Dla strony z dziennym limitem zapisuje tylko
okna, o które poprosisz, nigdy to, czy odwiedzono stronę, które podstrony
ani jak długo z niej korzystano.

Te dane zostają w prywatnym magazynie Posato na urządzeniu, dopóki ich nie
zmienisz albo nie usuniesz. Na Macu, iPhonie, Linuxie i Windows te dane, z
wyjątkiem wyboru aplikacji na iPhonie, mogą też trafić do kopii zapasowych
urządzenia, takich jak iCloud Backup, Time Machine, kopia katalogu domowego na
Linuxie albo kopia folderu użytkownika na Windows, zgodnie z ustawieniami
kopii zapasowych. Na Androidzie Posato
wyłącza swoje dane z kopii zapasowych Androida i z przenoszenia danych na nowe
urządzenie.
Na Macu przeniesienie Posato do Kosza nie usuwa tych danych; zostają w
folderze danych aplikacji Posato, dopóki ich nie usuniesz. Na Linuxie
usunięcie pakietu też ich nie usuwa; zostają w folderze Posato w danych
aplikacji katalogu domowego, dopóki ich nie usuniesz. Na Windows
odinstalowanie Posato ich nie usuwa; zostają w folderze `Posato` w lokalnych
danych aplikacji Twojego konta użytkownika, dopóki ich nie usuniesz.

Gdy synchronizacja jest włączona, przez iCloud albo folder, Posato przechowuje
też historię zsynchronizowanych zmian w swoim prywatnym magazynie na każdym
połączonym urządzeniu. Historia zawiera:

- każdy utworzony, przemianowany albo usunięty zestaw;
- każdą stronę dodaną do zestawu albo z niego usuniętą;
- każdą regułę otwierania strony na chwilę w trakcie pauzy ustawioną albo
  usuniętą;
- każdy dzienny limit ustawiony albo usunięty dla strony oraz każde okno, o
  które poproszono albo które zamknięto wcześniej;
- który zestaw jest domyślny i którego zestawu użyła każda sesja i każdy
  harmonogram;
- kiedy dawne sesje się zaczęły, na kiedy zaplanowano ich koniec i czy
  zakończono je wcześniej;
- kiedy zaczęła się każda przerwa w zaplanowanej pauzie, jak długo trwała i
  czy zakończono ją wcześniej;
- kiedy wprowadzono każdą zmianę.

Wpisy sprzed Posato 1.3 zapisują też zmiany wspólnej nazwy grupy aplikacji,
której Posato wtedy używało. Zmiana albo usunięcie strony lub zestawu nie
wymazuje od razu z tej historii wcześniejszych wpisów. Od Posato 1.8
urządzenie po synchronizacji może zastąpić wpisy starsze niż 8 dni jednym
podsumowaniem zestawów, stron i harmonogramów, które z nich wynikają.
Podsumowanie może pomijać nazwy i strony usuniętych zestawów, szczegóły
usuniętych harmonogramów oraz każdą sesję, przerwę i pominiętą lub zakończoną
zaplanowaną pauzę starszą niż mniej więcej miesiąc i nie zachowuje żadnego
okna dziennego limitu starszego niż dwa dni. Na Macu i iPhonie Posato
przechowuje razem z tą historią także jednokierunkowy skrót identyfikatora,
który system udostępnia dla tego urządzenia, aby rozpoznawać własne zmiany;
Posato go nie synchronizuje. Historia, razem z ewentualnym podsumowaniem, jest przechowywana do
zakończenia operacji **Usuń przestrzeń** na tym urządzeniu albo do usunięcia z
niego danych Posato i może trafić do kopii zapasowych urządzenia tak jak dane powyżej.

Posato nie zbiera historii przeglądania, odwiedzanych stron, tego, które
strony zostały wstrzymane, tego, jak często otwierasz aplikacje, wyników
użycia ani żadnego innego zapisu aktywności poza opisanymi wyżej oknami
dziennego limitu. Historia zaplanowanych pauz
opisana wyżej zostaje na urządzeniu i nie zawiera stron, aplikacji ani godzin.

## Synchronizacja z iCloud

Synchronizacja z iCloud jest opcjonalna i wyłączona, dopóki nie wybierzesz
**Synchronizuj z iCloud**.

- Zestawy (ich nazwy, ich strony, reguła otwierania każdej strony na chwilę
  w trakcie pauzy albo jej dzienny limit i który jest domyślny), okna
  dziennego limitu, o które poprosisz, w zmianach sprzed Posato 1.3
  wspólna nazwa grupy aplikacji, początek i koniec sesji oraz harmonogramy, w
  tym pominięte i wcześniej zakończone zaplanowane pauzy i zrobione w nich
  przerwy, są szyfrowane na urządzeniu, zanim trafią do prywatnej bazy CloudKit Twojego
  własnego konta iCloud. Twórca Posato nie może ich odczytać ani uzyskać do
  nich dostępu.
- Każda zmiana i rejestracja każdego urządzenia są zapisane jako osobny
  zaszyfrowany rekord, a te rekordy gromadzą się w Twojej bazie iCloud, dopóki
  nie wybierzesz **Usuń przestrzeń**; Posato nie czyści ich automatycznie.
- Klucz szyfrowania jest udostępniany między urządzeniami przez Pęk kluczy
  iCloud.
- Wybór aplikacji nigdy nie jest synchronizowany; każde urządzenie
  przechowuje własny.
- Apple prowadzi iCloud i może obserwować informacje techniczne potrzebne do
  jego świadczenia, takie jak powiązanie z kontem, czas, rozmiary rekordów i
  ich liczby, zgodnie z własną polityką prywatności Apple.
- Gdy na urządzeniu, które synchronizuje się z iCloud, rozpoczniesz pauzę
  albo zakończysz ją wcześniej, Posato zapisuje też mały rekord, który mówi
  tylko, że pauza się zaczęła albo skończyła, aby iPhone mógł pokazać
  powiadomienie. Nie ma w nim nazwy zestawu, strony, aplikacji ani
  urządzenia, nie ma też długości pauzy. Apple może widzieć, kiedy te rekordy są zapisywane.

**Usuń przestrzeń** usuwa zsynchronizowane rekordy Posato, w tym rekordy
powiadomień o pauzie i subskrypcje powiadomień Twojego iPhone'a, z Twojej bazy
iCloud, historię zsynchronizowanych zmian na urządzeniu, na którym usuwasz
przestrzeń, oraz klucz przestrzeni z Pęku kluczy iCloud, więc inne urządzenia
też tracą dostęp do przestrzeni; ich własne kopie zestawów, sesji i historii
zmian zostają na tych urządzeniach, dopóki nie usuniesz tam przestrzeni.
Zestawy i strony zapisane na urządzeniu, na którym usuwasz przestrzeń, zostają
na tym urządzeniu. Apple może przechowywać
kopie przez pewien czas zgodnie z własnymi zasadami. Jeśli wszystkie kopie
klucza zostaną utracone, zsynchronizowanych danych nie da się odzyskać.

## Synchronizacja przez folder

Synchronizacja przez folder jest opcjonalna i wyłączona, dopóki nie
wybierzesz folderu w Posato. To jedyna synchronizacja na Linuxie, Androidzie
i Windows, a na Macu i iPhonie zastępuje synchronizację z iCloud dla tej
przestrzeni.

- Posato zapisuje folder `Posato` wewnątrz wybranego folderu. Jest w nim jeden
  plik z losowymi identyfikatorami przestrzeni oraz, dla każdej zmiany,
  osobny plik zaszyfrowany na urządzeniu tym samym szyfrowaniem co
  synchronizacja z iCloud: zestawy (ich nazwy, ich strony, reguła otwierania
  każdej strony na chwilę w trakcie pauzy albo jej dzienny limit i który jest
  domyślny), okna dziennego limitu, o które poprosisz, początek i
  koniec sesji oraz harmonogramy, w tym pominięte i wcześniej zakończone
  zaplanowane pauzy i zrobione w nich przerwy. Wybór aplikacji nigdy nie jest
  synchronizowany; każde urządzenie przechowuje własny.
- Te pliki gromadzą się w folderze, dopóki nie wybierzesz **Usuń
  przestrzeń**, co usuwa z niego folder Posato. Posato nie czyści ich
  automatycznie.
- Posato samo niczego nie wysyła. Usługa, która utrzymuje folder w
  synchronizacji, na przykład Dropbox, OneDrive, iCloud Drive albo Syncthing,
  kopiuje pliki zgodnie z własną polityką prywatności. Nie może odczytać ich
  treści, ale może obserwować informacje techniczne, takie jak nazwy plików,
  które są losowe, rozmiary, liczby i czas zmian plików, i może przez jakiś
  czas przechowywać wcześniejsze wersje albo usunięte pliki.
- Przy synchronizacji przez folder każde urządzenie przechowuje klucz
  przestrzeni w pliku w prywatnym magazynie Posato, który może czytać tylko
  Twoje konto użytkownika, a nie w Pęku kluczy iCloud. Na Androidzie plik jest
  też zaszyfrowany kluczem, który nigdy nie opuszcza Android Keystore tego
  telefonu. Na Macu, iPhonie, Linuxie i Windows plik klucza może trafić do kopii
  zapasowych urządzenia tak jak dane powyżej.
- Aby dodać urządzenie, Posato na urządzeniu w przestrzeni pokazuje
  jednorazowy kod parowania, także jako kod QR i jako odnośnik `posato://`,
  który zawiera tylko ten kod. Umieszcza klucz przestrzeni w folderze,
  zaszyfrowany kluczem wyprowadzonym z kodu. Usuwa ten plik, gdy nowe
  urządzenie dołączy albo gdy zamkniesz kod, a jeśli kod wygasł po 10
  minutach, przy następnym uruchomieniu Posato albo pokazaniu nowego kodu. Posato
  pokazuje kod QR, ale nie używa aparatu. Jeśli udostępnisz odnośnik przez
  wiadomość, pocztę albo schowek, przechodzi on przez wybraną aplikację.
  Każdy, kto ma kod albo odnośnik i może otworzyć folder albo kopię tego
  pliku w historii plików, może odzyskać klucz przestrzeni, nawet po
  wygaśnięciu kodu, więc udostępniaj je tylko własnym urządzeniom.

**Usuń przestrzeń** usuwa folder Posato z wybranego folderu, jeśli to
urządzenie nadal ma do niego dostęp, oraz plik klucza przestrzeni i historię
zsynchronizowanych zmian na urządzeniu, na którym usuwasz przestrzeń. Inne
urządzenia przechowują własne kopie zestawów, sesji, historii zmian i pliku
klucza, dopóki nie usuniesz tam przestrzeni. Usługa synchronizacji może
przechowywać wcześniejsze wersje plików zgodnie z własnymi zasadami. Jeśli
wszystkie kopie klucza zostaną utracone, zsynchronizowanych danych nie da się
odzyskać.

## Czas przed ekranem na iPhonie

Na iPhonie Posato korzysta z mechanizmu Czas przed ekranem firmy Apple, aby
wstrzymywać wybrane strony i aplikacje. Wybór aplikacji to wybory
systemowe, których Posato nie może odczytać i które zostają na urządzeniu; Posato nie otrzymuje od Czasu
przed ekranem nazw aplikacji ani danych o użyciu. Aby harmonogram mógł
wystartować przy zamkniętym Posato, Posato przechowuje kopię harmonogramów, zrobionych
w nich przerw oraz stron każdego zestawu, ich reguł otwierania na chwilę i
wyboru aplikacji w magazynie dzielonym tylko z własnym
rozszerzeniem Czasu przed ekranem na tym samym iPhonie. Ta kopia nigdy nie
opuszcza urządzenia, jest wyłączona z kopii zapasowych urządzenia i jest
usuwana, gdy usuwane są dane Posato albo przestrzeń.

## Wstrzymywanie na Macu

Na Macu pomocnik Posato w tle wstrzymuje wybrane strony, kierując ruch
przeglądarki przez lokalne proxy na Macu, gdy sesja jest aktywna. Pomocnik
sprawdza każde żądanie tylko tak długo, jak jest to potrzebne, aby je
przepuścić albo wstrzymać, i nie zapisuje go ani nie wysyła. Aby pokazać stronę pauzy w
bieżącej karcie Safari albo Chrome, Posato może użyć uprawnienia
Automatyzacja; odczytuje wtedy tylko adres bieżącej karty w tej chwili i nie
prowadzi zapisu. Dla strony, która otwiera się na chwilę w trakcie pauzy, adres
strony pauzy zawiera tylko godzinę jej następnego otwarcia, a dla strony z
dziennym limitem tylko minuty, które zostały na dziś, nigdy samą
stronę. Posato nie odszyfrowuje ruchu HTTPS.

Jeśli zdecydujesz, aby na Macu rozpoczynać sesje bez hasła administratora,
pomocnik przechowuje zapis tego uprawnienia w pliku systemowym, który może czytać
tylko system. Zapis zawiera numer użytkownika i identyfikator systemowy konta
na Macu oraz identyfikator sprzętowy Maca. Nigdy nie opuszcza Maca i jest
usuwany, gdy wyłączysz tę opcję albo usuniesz Posato z tego Maca.

## Wstrzymywanie na Linuxie

Na Linuxie Posato instaluje jednorazowo, po podaniu Twojego hasła, usługę
pauzy, która działa z uprawnieniami systemowymi. Żądania może do niej wysyłać tylko Twoje
konto użytkownika i system. W trakcie pauzy usługa:

- dodaje każdą wstrzymaną stronę i jej nazwę `www` do pliku systemowego
  `/etc/hosts`, który mogą czytać inne konta użytkownika na komputerze, i
  usuwa je, gdy pauza się kończy;
- kieruje wyszukiwanie nazw na komputerze do resolvera działającego w usłudze.
  Resolver odpowiada na wstrzymaną stronę i jej subdomeny adresem, który
  nigdzie nie prowadzi, a każde inne zapytanie przekazuje bez zmian do
  serwerów DNS, których komputer już używa. Tylko porównuje każdą nazwę z
  pauzą: nie zapisuje nazw, nie loguje ich i nigdzie nie wysyła nazwy
  wstrzymanej strony. Zmiana znika, gdy pauza się kończy, a Twoje
  ustawienia sieci zostają takie, jak były. Jeśli usługa nieoczekiwanie
  się zatrzyma, zmiana znika od razu, więc nazwy nadal działają;
- zamyka wybrane wstrzymane programy, które działają na Twoim koncie
  użytkownika, sprawdzając, którym programem jest każdy działający proces,
  bez czytania ani przechowywania tego, co w nim robisz.

Usługa przechowuje Twoją nazwę użytkownika i numer użytkownika w pliku konfiguracji
systemowej, a wymuszaną pauzę, wraz ze stronami i położeniem programów, w
pliku systemowym, który może czytać tylko system, aby pauza przetrwała ponowne
uruchomienie komputera. Po zakończeniu pauzy plik z pauzą przechowuje tylko
identyfikator sesji, dopóki Posato
go nie odczyta. Usunięcie pakietu usuwa usługę, przywraca `/etc/hosts` i
usługę nazw oraz usuwa oba pliki. Nic, czym zajmuje się usługa, nie opuszcza komputera.

Gdy strona z dziennym limitem jest otwarta na czas okna, usługa przechowuje
w pamięci adresy sieciowe, które podała dla tej strony, aby po zamknięciu okna
móc zakończyć połączenia z tą stroną. Zapomina je przy zamknięciu okna i
nigdy ich nie zapisuje ani nie umieszcza w dziennikach. Plik z pauzą
przechowuje też, do końca pauzy, godziny, w których strona jest otwarta na
czas okna, o które poprosisz.

## Wstrzymywanie na Windows

Na Windows instalator Posato ustawia usługę pauzy, która działa z
uprawnieniami systemowymi, za zgodą administratora. Żądania może do niej
wysyłać tylko Twoje konto użytkownika i system. W trakcie pauzy usługa:

- mniej więcej raz na minutę sprawdza adresy każdej wstrzymanej strony i jej
  nazwy `www` i dodaje reguły Platformy filtrowania systemu Windows, które
  zatrzymują połączenia Twojego konta użytkownika z nimi, a gdy pauza się
  kończy, usuwa te reguły;
- dodaje tymczasową regułę rozwiązywania nazw systemu Windows, która kieruje
  wyszukiwanie nazw na komputerze do resolvera działającego w usłudze.
  Resolver odpowiada na wstrzymaną stronę i jej subdomeny adresem, który
  nigdzie nie prowadzi, a każde inne zapytanie przekazuje bez zmian do
  serwerów DNS, których komputer już używa. Tylko porównuje każdą nazwę z
  pauzą: nie zapisuje nazw, nie loguje ich i nigdzie nie wysyła nazwy
  wstrzymanej strony. Reguła znika, gdy pauza się kończy, a Twoje
  ustawienia sieci zostają takie, jak były. Jeśli usługa nieoczekiwanie
  się zatrzyma, Windows wysyła nazwy do tych serwerów, a reguła od razu
  znika, więc nazwy nadal działają;
- zamyka wybrane wstrzymane programy, które działają na Twoim koncie
  użytkownika, sprawdzając, którym programem jest każdy działający proces,
  bez czytania ani przechowywania tego, co w nim robisz.

W plikach, które mogą otworzyć tylko system i administratorzy, usługa
przechowuje nazwę Twojego konta i jego identyfikator zabezpieczeń oraz wymuszaną pauzę,
wraz ze stronami, położeniem programów i godzinami, w których strona jest
otwarta na czas okna, o które poprosisz, aby pauza przetrwała ponowne
uruchomienie komputera. Po zakończeniu pauzy plik z pauzą przechowuje tylko
identyfikator sesji, dopóki Posato go nie odczyta. Odinstalowanie Posato usuwa usługę, jej
reguły i oba pliki. Posato czyta skróty z menu Start, aby dało się wybrać
programy do pauzy; lista zostaje na komputerze. Nic, czym zajmuje się usługa,
nie opuszcza komputera.

## Wstrzymywanie na Androidzie

Na Androidzie Posato potrzebuje kilku uprawnień, każdego nadanego w
ustawieniach Androida:

- **VPN.** Gdy trwa pauza ze stronami, Posato uruchamia lokalny VPN, który
  przenosi tylko zapytania o nazwy, czyli pytania telefonu o adres strony. Sam
  odpowiada na wstrzymane nazwy, a każde inne zapytanie przekazuje do serwera
  DNS sieci, w której jesteś, albo do Google Public DNS, gdy ta sieć nie
  oferuje żadnego, z którego Posato może skorzystać. Żaden inny ruch nie
  wchodzi do VPN, a Posato nie zapisuje ani nie przechowuje zapytań.
- **Dostęp do danych o użyciu.** Gdy trwa pauza z aplikacjami, Posato sprawdza
  około dwa razy na sekundę, która aplikacja jest na wierzchu, aby zasłonić
  wstrzymaną aplikację ekranem pauzy. Przechowuje w pamięci tylko aplikację na
  wierzchu w danej chwili i nie zapisuje użycia aplikacji.
- **Wyświetlanie nad innymi aplikacjami**, aby pokazać ekran pauzy.
- **Powiadomienia i dokładne alarmy**, aby pauzy i harmonogramy zaczynały się
  i kończyły o czasie, gdy Posato jest zamknięte. Ciche powiadomienie widać,
  gdy Posato utrzymuje je w działaniu.
- **Folder wybrany do synchronizacji przez folder**, wskazany w systemowym
  wyborze folderu Androida. Posato czyta i zapisuje tylko ten folder. Posato
  1.6.0 i wcześniejsze wersje prosiły zamiast tego o dostęp do wszystkich
  plików i również używały go tylko do tego folderu.

Posato czyta listę aplikacji, które można otworzyć z launchera, aby dało się
wybrać aplikacje do pauzy; lista zostaje na telefonie. Wymuszana pauza, wraz
ze stronami, nazwami pakietów aplikacji i godzinami, w których strona jest
otwarta na czas okna, o które poprosisz, jest przechowywana w prywatnym
magazynie Posato do końca pauzy, aby przetrwała ponowne uruchomienie telefonu.

## Eksport i import

Możesz wyeksportować zestawy do pliku i zaimportować go na innym urządzeniu.
Plik zawiera nazwy zestawów i strony, regułę każdej strony, która otwiera się
na chwilę w trakcie pauzy, dzienny limit każdej strony, która go ma, który
zestaw jest domyślny, oraz harmonogramy. Nigdy nie zawiera okien dziennego
limitu, o które poprosisz, wyboru aplikacji, sesji, historii, nazw
urządzeń ani kluczy synchronizacji. Posato zapisuje plik tylko tam, gdzie go
zapisujesz albo udostępniasz, i samo nigdzie niczego nie wysyła.

- Bez kodu każdy, kto dostanie plik, może odczytać zestawy i strony.
- Przy **Chroń kodem** plik jest szyfrowany kluczem wyprowadzonym z
  dziewięcioznakowego kodu, który Posato pokazuje raz i którego nie
  przechowuje. Kod powstrzymuje przypadkowego czytelnika pliku, który trafi do
  niewłaściwej osoby, ale ktoś, kto ma plik i poświęci dużo mocy obliczeniowej
  na zgadywanie, mógłby go otworzyć, więc wysyłaj plik i kod tylko tam, gdzie
  im ufasz.
- Na iPhonie udostępniony plik to tymczasowa kopia, którą Posato usuwa, gdy
  arkusz udostępniania się zamyka, a importowany plik jest czytany z
  tymczasowej kopii, którą Posato usuwa po odczytaniu.

Import zmienia zestawy i harmonogramy tak jak ręczna edycja; jeśli
synchronizacja jest włączona, zmiany docierają na inne urządzenia.

## Powiadomienia

Na Macu i iPhonie Posato może pokazywać lokalne powiadomienia, gdy pauza
kończy się albo zaczyna na innym urządzeniu. Tworzy je na urządzeniu system
powiadomień tego urządzenia; Posato nie wysyła z ich powodu niczego na serwer.
Możesz je wyłączyć w O Posato albo w ustawieniach urządzenia.

Gdy kończy się okno otwarte dla strony z dziennym limitem, urządzenie, na
którym je otwarto, może też pokazać powiadomienie z minutami, które zostały
na dziś. Nigdy nie podaje nazwy strony i wyłącza je ten sam przełącznik.

Na iPhonie, który synchronizuje się z iCloud i ma te powiadomienia włączone,
pauza rozpoczęta albo zakończona wcześniej na innym urządzeniu może też
dotrzeć jako powiadomienie push, gdy Posato jest zamknięte. iCloud wysyła je
przez usługę push Apple, która daje Twojemu iPhone'owi token push dla Posato;
treść powiadomienia jest ogólna i nie wymienia zestawu, strony ani
urządzenia. Wyłączenie tych powiadomień albo synchronizacji z iCloud je
zatrzymuje.

## Aktualizacje na Macu

Posato na iPhone'a, Linuxa, Androida i Windows samo nie sprawdza aktualizacji. Na Macu
Posato pyta, zanim będzie sprawdzać aktualizacje automatycznie. Jeśli się
zgodzisz, sprawdza raz dziennie, gdy aplikacja działa. Możesz wyłączyć
automatyczne sprawdzanie albo wybrać Sprawdź aktualizacje. Każda
aktualizacja wymaga Twojego działania, aby ją pobrać i zainstalować, a
instalacja czeka, aż żadna sesja nie będzie aktywna.

Informacje o aktualizacjach i pliki do pobrania pochodzą z GitHub Releases
przez Sparkle, bibliotekę aktualizacji dołączoną do Posato. Żądania nie
zawierają listy stron, wyboru aplikacji, sesji, danych iCloud, identyfikatora
instalacji ani profilu systemu. Posato porównuje wersje i wymagania systemowe
na Macu.

GitHub i sieci dostarczania treści (CDN), z których korzysta, mogą otrzymać
adres IP, czas żądania,
żądany zasób i techniczne informacje o połączeniu. Adres pobierania wskazuje
wersję, o którą prosisz. Przetwarzają te informacje zgodnie z
[oświadczeniem o prywatności GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
GitHub udostępnia zbiorcze liczby pobrań; Posato nie dodaje analityki użycia
ani identyfikatora śledzenia. Otwarcie odnośnika do wydania albo pomocy w
przeglądarce podlega zasadom tej strony i ustawieniom przeglądarki.

Ustawienia aktualizacji są zapisane na tym Macu i nie są synchronizowane przez
iCloud. Sparkle przechowuje stan sprawdzania aktualizacji i tymczasowe pliki
aktualizacji lokalnie.

## Diagnostyka

Posato nie zbiera ani nie wysyła diagnostyki, raportów awarii ani telemetrii.
Poza wybraną synchronizacją, zapytaniami, które przekazuje VPN na Androidzie,
oraz żądaniami aktualizacji opisanymi w sekcji „Aktualizacje na Macu”, Posato nie
wykonuje własnych żądań sieciowych.
System operacyjny albo sklep z aplikacjami może zbierać diagnostykę zgodnie z
ustawieniami urządzenia i własnymi zasadami; Posato nie ma do niej dostępu i
nic do niej nie dodaje.

Jeśli prosisz o pomoc, podaj tylko wybrane informacje. Do publicznych
zgłoszeń nie należy dołączać nazw stron, nazw aplikacji, szczegółów urządzenia,
zrzutów ekranu ani dzienników.

## Dzieci

Posato nie jest przeznaczone do zarządzania urządzeniem innej osoby i
nie zbiera danych od nikogo.

## Zmiany

Zmiany tej polityki będą publikowane pod tym samym adresem z nową datą
obowiązywania.

## Kontakt

Pytania o prywatność: privacy@posato.app
