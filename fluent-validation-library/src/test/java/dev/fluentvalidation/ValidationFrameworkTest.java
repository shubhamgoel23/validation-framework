package dev.fluentvalidation;

import java.util.*;
import static dev.fluentvalidation.ValidationFramework.*;

/** Executable, dependency-free regression suite. Run with ./run-tests.sh. */
public final class ValidationFrameworkTest {
    static final class Address {
        String street, city;
        Address(String street,String city){this.street=street;this.city=city;}
        String getStreet(){return street;} String getCity(){return city;}
    }
    static final class User {
        String name,email,password,confirm,license; int age; boolean changingPassword, sms;
        Address address; List<String> phones; List<Address> previousAddresses;
        String getName(){return name;} String getEmail(){return email;} int getAge(){return age;}
        String getPassword(){return password;} String getConfirm(){return confirm;} String getLicense(){return license;}
        Address getAddress(){return address;} List<String> getPhones(){return phones;}
        List<Address> getPreviousAddresses(){return previousAddresses;}
    }
    public static void main(String[] args) {
        basicAndCustom(); nestedPaths(); collectionPaths(); conditionalAndCrossField(); nullAndReuse();
        System.out.println("All ValidationFramework checks passed.");
    }
    static void basicAndCustom(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("name",User::getName).notNull().satisfies(s->s.length()>=2,"Too short");
        v.ruleFor("email",User::getEmail).matches("^[^@]+@[^@]+\\.[^@]+$","Invalid email");
        User u=new User();u.name="A";u.email="broken";
        ValidationResult r=v.validate(u);
        eq(false,r.isValid()); paths(r,"name","email");
        eq("Too short",r.getErrors().get(0).getErrorMessage());
    }
    static void nestedPaths(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("address",User::getAddress).notNull().nested("",a->a,a->{
            a.ruleFor("street",Address::getStreet).notNull().satisfies(s->s.length()>=5,"Street too short");
            a.ruleFor("city",Address::getCity).notNull();
        });
        User u=new User();u.address=new Address("Ave",null);
        ValidationResult r=v.validate(u);paths(r,"address.street","address.city");
    }
    static void collectionPaths(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("phones",User::getPhones).notNull().forEach("",xs->xs,e->
            e.ruleFor("",x->x).matches("\\d{10}","Expected 10 digits"));
        User u=new User();u.phones=Arrays.asList("123",null,"1234567890");
        ValidationResult r=v.validate(u);paths(r,"phones[0]","phones[1]");
        ValidationBuilder<User> nested=validator();
        nested.ruleFor("previousAddresses",User::getPreviousAddresses).forEach("",xs->xs,e->
            e.ruleFor("city",Address::getCity).notNull());
        u.previousAddresses=Collections.singletonList(new Address("Main",null));
        paths(nested.validate(u),"previousAddresses[0].city");
    }
    static void conditionalAndCrossField(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("license",User::getLicense).notNull((x,u)->u.age>=18,"Required for adults");
        v.ruleFor("confirm",User::getConfirm).crossField((x,u)->x!=null&&x.equals(u.password),"Passwords differ")
            .satisfies(x->x.length()>=8,"Confirmation too short",(x,u)->u.changingPassword);
        v.ruleFor("phone",User::getPhones).satisfies((xs,u)->xs!=null&&!xs.isEmpty(),"SMS requires a phone",(xs,u)->u.sms);
        User u=new User();u.age=21;u.changingPassword=true;u.confirm="short";u.password="other";u.sms=true;
        paths(v.validate(u),"license","confirm","confirm","phone");
        u.age=16;u.changingPassword=false;u.sms=false;u.password="short";
        eq(true,v.validate(u).isValid());
    }
    static void nullAndReuse(){
        ValidationBuilder<User> v=validator();v.ruleFor("name",User::getName).notNull();
        paths(v.validate((User)null),"");
        User a=new User();a.name=null;paths(v.validate(a),"name");
        User b=new User();b.name="Ok";eq(true,v.validate(b).isValid());
        try{v.validate(a).getErrors().clear();throw new AssertionError("Errors must be immutable");}
        catch(UnsupportedOperationException expected){}
    }
    static void paths(ValidationResult r,String... expected){
        List<String> actual=new ArrayList<>();for(ValidationResult.ValidationError e:r.getErrors())actual.add(e.getFieldPath());
        eq(Arrays.asList(expected),actual);
    }
    static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+" but got "+actual);}
}
