// Standalone BLE protocol test peripheral for ESP32 Arduino core 2.x.
// DOES NOT connect to any motor, power stage or scooter harness.
// Settings are RAM variables only, with bounded integer parsing and readback.
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <stdlib.h>
#include <cstring>
static const char* SERVICE="0000ffe0-0000-1000-8000-00805f9b34fb";
static const char* CHARACTERISTIC="0000ffe1-0000-1000-8000-00805f9b34fb";
BLECharacteristic* channel;
static int deciA=100, deciKmh=250;
static bool helloSeen=false;
static char line[40]; static size_t used=0;static bool discard=false;
static void respond(const char* message){channel->setValue((uint8_t*)message,strlen(message));channel->notify();}
static bool decimal(const char*& p,int& v){v=0;int n=0;while(*p>='0'&&*p<='9'){if(++n>4)return false;v=v*10+(*p++-'0');}return n>0;}
static void command(const char* text){
  if(!strcmp(text,"HELLO?")){helloSeen=true;respond("VBEMU2\n");return;}
  if(!helloSeen){respond("ERR\n");return;}
  if(!strcmp(text,"CFG?")){char b[20];snprintf(b,sizeof(b),"CFG %d %d\n",deciA,deciKmh);respond(b);return;}
  if(!strncmp(text,"SET ",4)){
    const char* p=text+4;int a,s;
    if(decimal(p,a)&&*p++==' '&&decimal(p,s)&&*p=='\0'&&a<=1000&&s<=700){deciA=a;deciKmh=s;respond("ACK\n");return;}
  }
  respond("ERR\n");
}
class ServerCallbacks: public BLEServerCallbacks{
  void onConnect(BLEServer*) override{helloSeen=false;used=0;discard=false;}
  void onDisconnect(BLEServer* s) override{helloSeen=false;used=0;discard=false;s->startAdvertising();}
};
class RxCallbacks:public BLECharacteristicCallbacks{
  void onWrite(BLECharacteristic* c) override{
    std::string data=c->getValue();
    for(unsigned char ch:data){
      if(ch=='\n'){if(!discard){line[used]=0;command(line);}else respond("ERR\n");used=0;discard=false;}
      else if(ch=='\r')continue;
      else if(ch>=32&&ch<=126&&used<sizeof(line)-1&&!discard)line[used++]=(char)ch;
      else discard=true;
    }
  }
};
void setup(){
  BLEDevice::init("WS-VOLT-EMU");BLEServer* server=BLEDevice::createServer();server->setCallbacks(new ServerCallbacks());
  BLEService* svc=server->createService(SERVICE);
  channel=svc->createCharacteristic(CHARACTERISTIC,BLECharacteristic::PROPERTY_WRITE|BLECharacteristic::PROPERTY_NOTIFY|BLECharacteristic::PROPERTY_READ);
  channel->addDescriptor(new BLE2902());channel->setCallbacks(new RxCallbacks());channel->setValue("VBEMU2");svc->start();
  BLEAdvertising* adv=BLEDevice::getAdvertising();adv->addServiceUUID(SERVICE);adv->setScanResponse(true);adv->start();
}
void loop(){delay(100);}
