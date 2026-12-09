package dev.fluentvalidation;

import java.util.*;
import org.junit.jupiter.api.Test;
import static dev.fluentvalidation.ValidationFramework.*;
import static org.junit.jupiter.api.Assertions.*;

class ValidationFrameworkTest {
    static final class Address {
        String street,city,postalCode;
        Address(String street,String city,String postalCode){this.street=street;this.city=city;this.postalCode=postalCode;}
        String getStreet(){return street;} String getCity(){return city;} String getPostalCode(){return postalCode;}
    }
    static final class User {
        String name,email,password,confirm,license,state; int age; boolean changingPassword,sms;
        Address address; List<String> phones; List<Address> previousAddresses;
        Map<String,String> attributes; int[] codes;
        String getName(){return name;} String getEmail(){return email;} int getAge(){return age;}
        String getPassword(){return password;} String getConfirm(){return confirm;} String getLicense(){return license;}
        String getState(){return state;} Address getAddress(){return address;} List<String> getPhones(){return phones;}
        List<Address> getPreviousAddresses(){return previousAddresses;}
        Map<String,String> getAttributes(){return attributes;} int[] getCodes(){return codes;}
    }

    @Test void validatesBasicRulesAndSkipsNullForOrdinaryPredicates(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("name",User::getName).notNull().satisfies(s->s.length()>=2,"Too short");
        v.ruleFor("email",User::getEmail).matches("^[^@]+@[^@]+\\.[^@]+$","Invalid email");
        User u=new User();u.name=null;u.email="broken";
        ValidationResult r=v.validate(u);
        assertEquals(Arrays.asList("name","email"),paths(r));
        assertEquals("Must not be null",r.getErrors().get(0).getErrorMessage());
    }

    @Test void validatesNestedFieldsWithFullPaths(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("address",User::getAddress).notNull().compose(address -> {
            address.ruleFor("street",Address::getStreet).notNull().satisfies(s->s.length()>=5,"Street too short");
            address.ruleFor("city",Address::getCity).notNull();
        });
        User u=new User();u.address=new Address("Ave",null,null);
        assertEquals(Arrays.asList("address.street","address.city"),paths(v.validate(u)));
    }

    @Test void validatesCollectionElementsAndNestedCollections(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("phones",User::getPhones).notNull().forEach("",xs->xs,e->
            e.ruleFor("",x->x).notNull().matches("\\d{10}","Expected 10 digits"));
        User u=new User();u.phones=Arrays.asList("123",null,"1234567890");
        assertEquals(Arrays.asList("phones[0]","phones[1]"),paths(v.validate(u)));

        ValidationBuilder<User> nested=validator();
        nested.ruleFor("previousAddresses",User::getPreviousAddresses).forEach("",xs->xs,e->
            e.ruleFor("city",Address::getCity).notNull());
        u.previousAddresses=Collections.singletonList(new Address("Main",null,null));
        assertEquals(Collections.singletonList("previousAddresses[0].city"),paths(nested.validate(u)));
    }

    @Test void supportsConditionalAndCrossFieldRules(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("license",User::getLicense).notNull((x,u)->u.age>=18,"Required for adults");
        v.ruleFor("confirm",User::getConfirm).crossField((x,u)->x!=null&&x.equals(u.password),"Passwords differ")
            .satisfies(x->x.length()>=8,"Confirmation too short",(x,u)->u.changingPassword);
        v.ruleFor("phones",User::getPhones).satisfiesIncludingNull((xs,u)->xs!=null&&!xs.isEmpty(),"SMS requires a phone",(xs,u)->u.sms);
        User u=new User();u.age=21;u.changingPassword=true;u.confirm="short";u.password="other";u.sms=true;
        assertEquals(Arrays.asList("license","confirm","confirm","phones"),paths(v.validate(u)));
        u.age=16;u.changingPassword=false;u.sms=false;u.password="short";
        assertTrue(v.validate(u).isValid());
    }

    @Test void scopesNestedRulesToTheSelectedState(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("address",User::getAddress)
            .notNull("Address is required everywhere")
            .when((address,user)->"OH".equalsIgnoreCase(user.getState()))
            .compose(address->address.ruleFor("postalCode",Address::getPostalCode)
                .matches("\\d{5}","Ohio postal code must be 5 digits"));
        User u=new User();u.address=new Address("Main","Columbus","bad");u.state="OH";
        assertEquals(Collections.singletonList("address.postalCode"),paths(v.validate(u)));
        u.state="CA";
        assertTrue(v.validate(u).isValid());
        u.address=null;
        assertEquals(Collections.singletonList("address"),paths(v.validate(u)));
    }

    @Test void checksEmptyValuesAndDoesNotLeakStateBetweenValidations(){
        ValidationBuilder<User> v=validator();
        v.ruleFor("name",User::getName).notEmpty();
        v.ruleFor("phones",User::getPhones).notEmpty();
        v.ruleFor("attributes",User::getAttributes).notEmpty();
        v.ruleFor("codes",User::getCodes).notEmpty();
        User a=new User();a.name="";a.phones=Collections.emptyList();a.attributes=Collections.emptyMap();a.codes=new int[0];
        assertEquals(Arrays.asList("name","phones","attributes","codes"),paths(v.validate(a)));
        User b=new User();b.name="Sam";b.phones=Collections.singletonList("123");
        b.attributes=Collections.singletonMap("locale","en");b.codes=new int[]{1};
        assertTrue(v.validate(b).isValid());
        assertThrows(UnsupportedOperationException.class,()->v.validate(a).getErrors().clear());
        assertEquals(Collections.singletonList(""),paths(v.validate((User)null)));
    }

    private static List<String> paths(ValidationResult result){
        List<String> paths=new ArrayList<>();
        for(ValidationResult.ValidationError error:result.getErrors())paths.add(error.getFieldPath());
        return paths;
    }
}
